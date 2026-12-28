import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { ArticleVue, DemandeDetail } from './types.ts'

/** Session simulée, avec les permissions voulues. */
const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

/** Affiche l'application à l'adresse donnée. */
function afficher(chemin: string) {
  render(
    <MemoryRouter initialEntries={[chemin]}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

/** Article d'essai. */
const article: ArticleVue = {
  id: 11,
  code: 'PAP-A4',
  libelle: 'Papier A4',
  description: null,
  categorie: { id: 2, code: 'PAPIER', libelle: 'Papier et impression', actif: true, version: 0 },
  unite: 'rame',
  seuilAlerte: 10,
  actif: true,
  consigne: false,
  montantConsigne: null,
  version: 0,
}

/** Demande d'essai, avec le statut et les actions voulus. */
const demande = (statut: DemandeDetail['demande']['statut'], actions: Partial<DemandeDetail['actions']>): DemandeDetail => ({
  demande: {
    id: 42,
    directionId: 4,
    direction: 'Service de la comptabilité',
    demandeurId: 9,
    demandeur: 'Marie Joseph',
    magasinId: 1,
    objet: 'Fournitures du mois',
    statut,
    soumiseLe: '2026-12-08T14:00:00Z',
    nombreArticles: 1,
  },
  magasin: 'Magasin central',
  lignes: [{ id: 100, articleId: 11, code: 'PAP-A4', libelle: 'Papier A4', unite: 'rame', quantiteDemandee: 5, quantiteServie: 0, reste: 5 }],
  etapes: [{ id: 1, nature: 'SOUMISSION', auteurId: 9, auteur: 'Marie Joseph', date: '2026-12-08T14:00:00Z', commentaire: null }],
  actions: { valider: false, refuser: false, servir: false, cloturer: false, annuler: false, ...actions },
})

afterEach(() => vi.unstubAllGlobals())

describe('Module Stock', () => {
  it('montre au demandeur les seules entrées du stock qui le concernent', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_CATALOGUE_LIRE', 'STOCK_DEMANDE_CREER']) }),
    })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Demandes de fournitures' })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Catalogue' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'État du stock' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Inventaires' })).not.toBeInTheDocument()
  })

  it('soumet une demande avec les articles choisis dans le catalogue', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_CATALOGUE_LIRE', 'STOCK_DEMANDE_CREER']) }),
      'GET /api/stock/demandes?vue=MES_DEMANDES&page=0&taille=25': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/stock/articles?actif=true&taille=10&q=pa': () => ({ corps: { elements: [article], total: 1, page: 0, pages: 1 } }),
      'POST /api/stock/demandes': () => ({ statut: 201, corps: demande('SOUMISE', { annuler: true }) }),
      'GET /api/stock/demandes/42': () => ({ corps: demande('SOUMISE', { annuler: true }) }),
    })
    afficher('/stock/demandes')
    await userEvent.click(await screen.findByRole('button', { name: 'Nouvelle demande' }))
    await userEvent.type(screen.getByLabelText('Ajouter un article'), 'pa')
    await userEvent.click(await screen.findByRole('button', { name: 'Papier A4' }))
    const quantite = screen.getByLabelText('Quantité de Papier A4')
    await userEvent.clear(quantite)
    await userEvent.type(quantite, '5')
    await userEvent.click(screen.getByRole('button', { name: 'Soumettre la demande' }))

    expect(await screen.findByRole('heading', { name: 'Demande de fournitures n° 42' })).toBeInTheDocument()
    expect(screen.getByText('Attend le chef de service')).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/stock/demandes')?.corps).toEqual({
      objet: '',
      lignes: [{ articleId: 11, quantite: 5 }],
    })
  })

  it("propose au chef de service de valider, et rien d'autre", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_DEMANDE_VALIDER_SERVICE']) }),
      'GET /api/stock/demandes/42': () => ({ corps: demande('SOUMISE', { valider: true, refuser: true }) }),
      'POST /api/stock/demandes/42/validation': () => ({ corps: demande('VALIDEE_CHEF', {}) }),
    })
    afficher('/stock/demandes/42')
    await userEvent.click(await screen.findByRole('button', { name: 'Valider' }))
    expect(screen.queryByRole('button', { name: 'Servir' })).not.toBeInTheDocument()
    expect(appels.some((a) => a.cle === 'POST /api/stock/demandes/42/validation')).toBe(true)
  })

  it('sert une demande validée en partie', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER']) }),
      'GET /api/stock/demandes/42': () => ({ corps: demande('VALIDEE', { servir: true, cloturer: true }) }),
      'POST /api/stock/demandes/42/service': () => ({ corps: demande('PARTIELLEMENT_SERVIE', {}) }),
    })
    afficher('/stock/demandes/42')
    await userEvent.click(await screen.findByRole('button', { name: 'Servir' }))
    const champ = screen.getByLabelText('Quantité servie de Papier A4')
    expect(champ).toHaveValue(5)
    await userEvent.clear(champ)
    await userEvent.type(champ, '3')
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer la sortie' }))
    expect(appels.find((a) => a.cle === 'POST /api/stock/demandes/42/service')?.corps).toEqual({
      lignes: [{ ligneId: 100, quantite: 3 }],
    })
  })

  it("invite le gestionnaire à ouvrir le magasin s'il n'existe pas encore", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER', 'STOCK_MAGASIN_GERER']) }),
      'GET /api/stock/magasins': () => ({ corps: [] }),
      'POST /api/stock/magasins': () => ({ statut: 201, corps: {} }),
    })
    afficher('/stock/etat')
    await userEvent.click(await screen.findByRole('button', { name: 'Ouvrir le magasin' }))
    expect(appels.find((a) => a.cle === 'POST /api/stock/magasins')?.corps).toEqual({
      code: 'MAG-CENTRAL',
      libelle: 'Magasin central',
      directionId: 4,
    })
  })

  it('signale les articles à réapprovisionner', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_CONSULTER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/etat?sousSeuil=false': () => ({
        corps: [
          { articleId: 11, code: 'PAP-A4', libelle: 'Papier A4', categorie: 'Papier', unite: 'rame', seuilAlerte: 10, quantite: 4, sousSeuil: true },
          { articleId: 12, code: 'STY', libelle: 'Stylo', categorie: 'Bureau', unite: 'boîte', seuilAlerte: 0, quantite: 30, sousSeuil: false },
        ],
      }),
    })
    afficher('/stock/etat')
    expect(await screen.findByText('État du stock — Magasin central')).toBeInTheDocument()
    expect(await screen.findAllByText('à réapprovisionner')).toHaveLength(1)
    expect(screen.queryByRole('button', { name: 'Enregistrer une livraison' })).not.toBeInTheDocument()
  })

  it('remet les dotations de la période et signale le stock insuffisant', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/dotations': () => ({
        corps: [
          { id: 3, magasinId: 1, directionId: 5, direction: 'Service juridique', articleId: 20, articleCode: 'EAU-BT',
            articleLibelle: "Bouteilles d'eau", unite: 'caisse', quantite: 4, periodicite: 'MENSUELLE', actif: true,
            version: 0, periode: '2026-12', distributionId: null, quantiteRemise: null, enStock: 6 },
        ],
      }),
      'POST /api/stock/magasins/1/dotations/distribution': () => ({
        corps: [
          { dotationId: 3, direction: 'Service juridique', article: "Bouteilles d'eau", resultat: 'DISTRIBUEE' },
          { dotationId: 4, direction: 'DAF', article: 'Gallon', resultat: 'STOCK_INSUFFISANT' },
        ],
      }),
    })
    afficher('/stock/dotations')
    expect(await screen.findByText('2026-12 : à remettre (6 en stock)')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Remettre les dotations de la période (1)' }))
    expect(await screen.findByText('1 dotation(s) remise(s). Stock insuffisant pour : Gallon (DAF).')).toBeInTheDocument()
    expect(appels.some((a) => a.cle === 'POST /api/stock/magasins/1/dotations/distribution')).toBe(true)
  })

  it('montre les vides consignés à rendre et enregistre un retour', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/consignes': () => ({
        corps: [
          { articleId: 21, code: 'EAU-GAL', libelle: "Gallon d'eau 5 gal", unite: 'gallon', montantConsigne: 150,
            recus: 10, rendus: 0, detenus: 10, pleinsEnStock: 4, videsARendre: 6, consigneDetenue: 1500 },
        ],
      }),
      'GET /api/stock/magasins/1/consignes/retours': () => ({ corps: { elements: [], page: 0, pages: 0, total: 0 } }),
      'POST /api/stock/magasins/1/consignes/retours': () => ({ statut: 201, corps: {} }),
    })
    afficher('/stock/consignes')
    expect(await screen.findByText('1 500,00')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Rendre des vides' }))
    await userEvent.type(screen.getByLabelText('Fournisseur'), 'Culligan')
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer le retour' }))
    await screen.findByText('Gallons consignés — Magasin central')
    expect(appels.find((a) => a.cle === 'POST /api/stock/magasins/1/consignes/retours')?.corps).toMatchObject({
      articleId: 21,
      quantite: 6,
      fournisseur: 'Culligan',
    })
  })

  it('ajoute une catégorie au catalogue', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_ARTICLE_GERER']) }),
      'GET /api/stock/articles?page=0&taille=50': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/stock/categories': () => ({ corps: [article.categorie] }),
      'POST /api/stock/categories': () => ({ statut: 201, corps: { id: 9, code: 'CARBURANT', libelle: 'Carburant', actif: true, version: 0 } }),
    })
    afficher('/stock/articles')
    await userEvent.click(await screen.findByRole('button', { name: 'Catégories' }))
    await userEvent.type(screen.getByLabelText('Code de la catégorie'), 'carburant')
    await userEvent.type(screen.getByLabelText('Libellé de la catégorie'), 'Carburant')
    await userEvent.click(screen.getByRole('button', { name: 'Ajouter la catégorie' }))
    await vi.waitFor(() =>
      expect(appels.find((a) => a.cle === 'POST /api/stock/categories')?.corps).toEqual({ code: 'CARBURANT', libelle: 'Carburant' }),
    )
  })

  it('crée un article absent du catalogue pendant la saisie d\'une livraison', async () => {
    const nouveau = { ...article, id: 30, code: 'TONER-X', libelle: 'Toner X' }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER', 'STOCK_ARTICLE_GERER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/etat?sousSeuil=false': () => ({ corps: [] }),
      'GET /api/stock/categories': () => ({ corps: [article.categorie] }),
      'POST /api/stock/articles': () => ({ statut: 201, corps: nouveau }),
      'POST /api/stock/magasins/1/entrees': () => ({ statut: 201, corps: { entree: { id: 5 }, lignes: [] } }),
    })
    afficher('/stock/etat')
    await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer une livraison' }))
    await userEvent.click(screen.getByRole('button', { name: 'Créer un nouvel article' }))
    const dialogue = await screen.findByRole('dialog', { name: 'Nouvel article' })
    await userEvent.type(within(dialogue).getByLabelText('Code'), 'toner-x')
    await userEvent.type(within(dialogue).getByLabelText('Libellé'), 'Toner X')
    await userEvent.type(within(dialogue).getByLabelText('Unité'), 'cartouche')
    await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer' }))
    expect(await screen.findByText('Toner X')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Fournisseur'), 'Bureautique SA')
    await userEvent.click(screen.getByRole('button', { name: "Enregistrer l'entrée" }))
    await vi.waitFor(() =>
      expect(appels.find((a) => a.cle === 'POST /api/stock/magasins/1/entrees')?.corps).toMatchObject({
        lignes: [{ articleId: 30, quantite: 1 }],
      }),
    )
  })

  it("n'enregistre la livraison qu'une fois quand sa facture ne passe pas du premier coup", async () => {
    let essais = 0
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_GERER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/etat?sousSeuil=false': () => ({ corps: [] }),
      'GET /api/stock/articles?actif=true&taille=10&q=pa': () => ({ corps: { elements: [article], total: 1, page: 0, pages: 1 } }),
      'POST /api/stock/magasins/1/entrees': () => ({ statut: 201, corps: { entree: { id: 5 }, lignes: [] } }),
      'POST /api/stock/entrees/5/factures': () => (++essais === 1 ? { statut: 500, corps: { detail: 'Envoi interrompu.' } } : { statut: 201, corps: {} }),
    })
    afficher('/stock/etat')
    await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer une livraison' }))
    await userEvent.type(screen.getByLabelText('Fournisseur'), 'Papeterie du Centre')
    await userEvent.type(screen.getByLabelText('Ajouter un article'), 'pa')
    await userEvent.click(await screen.findByRole('button', { name: 'Papier A4' }))
    await userEvent.upload(screen.getByLabelText(/^Facture/), new File(['%PDF'], 'facture.pdf', { type: 'application/pdf' }))
    await userEvent.click(screen.getByRole('button', { name: "Enregistrer l'entrée" }))
    expect(await screen.findByText('Envoi interrompu.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Envoyer la facture' }))
    await vi.waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(essais).toBe(2)
    expect(appels.filter((a) => a.cle === 'POST /api/stock/magasins/1/entrees')).toHaveLength(1)
  })

  it('montre les livraisons dont la facture manque', async () => {
    const livraison = { id: 5, magasinId: 1, fournisseur: 'Papeterie du Centre', numeroBonLivraison: 'BL-118', dateReception: '2026-12-08', observations: null, creeLe: '2026-12-08T14:00:00Z', factures: 0 }
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['STOCK_CONSULTER']) }),
      'GET /api/stock/magasins': () => ({ corps: [{ id: 1, code: 'MC', libelle: 'Magasin central', directionId: 4, actif: true, version: 0 }] }),
      'GET /api/stock/magasins/1/entrees?sansFacture=false&page=0&taille=25': () => ({
        corps: { elements: [livraison, { ...livraison, id: 6, fournisseur: 'Bureautique SA', factures: 1 }], total: 2, page: 0, pages: 1 },
      }),
      'GET /api/stock/magasins/1/entrees?sansFacture=true&page=0&taille=25': () => ({ corps: { elements: [livraison], total: 1, page: 0, pages: 1 } }),
    })
    afficher('/stock/livraisons')
    expect(await screen.findByRole('button', { name: 'Voir la facture' })).toBeInTheDocument()
    await userEvent.click(screen.getByLabelText('Sans facture seulement'))
    await vi.waitFor(() => expect(screen.queryByText('Bureautique SA')).not.toBeInTheDocument())
    expect(screen.getByText('Manque')).toBeInTheDocument()
    // Qui consulte seulement ne peut pas joindre.
    expect(screen.queryByRole('button', { name: 'Joindre la facture' })).not.toBeInTheDocument()
  })
})
