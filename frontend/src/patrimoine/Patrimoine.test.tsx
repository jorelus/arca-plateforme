import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { BienConfie, FicheBien, RapportImport } from './types.ts'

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

/** Ordinateur d'essai, confié à l'agent. */
const portable: BienConfie = {
  id: 12,
  numeroInventaire: 'ARCA-INF-2026-0001',
  categorie: 'Matériel informatique',
  libelle: 'Ordinateur portable Dell Latitude',
  numeroSerie: 'SN-1',
  statut: 'EN_SERVICE',
  depuis: '2026-11-02',
  affectationId: 3,
}

/** Fiche complète du même ordinateur. */
const fiche: FicheBien = {
  id: 12,
  numeroInventaire: 'ARCA-INF-2026-0001',
  numeroRepris: false,
  categorieId: 1,
  categorie: 'Matériel informatique',
  domaine: 'INFORMATIQUE',
  champsInformatiques: true,
  designation: 'Ordinateur portable',
  marque: 'Dell',
  modele: 'Latitude',
  numeroSerie: 'SN-1',
  dateAchat: null,
  fournisseur: null,
  valeurAchat: null,
  finGarantie: '2027-11-01',
  statut: 'EN_SERVICE',
  lieuId: null,
  lieu: null,
  directionId: 4,
  direction: 'Service informatique',
  observations: null,
  nomReseau: null,
  adresseMac: null,
  systemeExploitation: 'Windows 11',
  processeur: null,
  memoire: null,
  stockage: null,
  dateReforme: null,
  decisionReforme: null,
  motifReforme: null,
  affectationEnCours: {
    id: 3,
    type: 'AGENT',
    beneficiaire: 'Marie Pierre (M-001)',
    dateDebut: '2026-11-02',
    dateFin: null,
    observations: null,
    observationsFin: null,
  },
  historique: [],
  modifiable: true,
  version: 0,
}

afterEach(() => vi.unstubAllGlobals())

describe('Module Patrimoine', () => {
  it('ouvre « Mes biens » à tout agent et le reste aux gestionnaires', async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: session([]) }) })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Mes biens' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Biens' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Logiciels et licences' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Pièces de maintenance' })).not.toBeInTheDocument()
  })

  it('montre au gestionnaire de la logistique les biens mais pas les licences', async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: session(['PATRIMOINE_LOGISTIQUE_GERER']) }) })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Biens' })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: "Demandes d'intervention" })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Logiciels et licences' })).not.toBeInTheDocument()
  })

  it("signale un problème sur un bien confié à l'agent", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/patrimoine/mes-biens': () => ({ corps: [portable] }),
      'GET /api/patrimoine/mes-interventions?v=0': () => ({ corps: [] }),
      'GET /api/patrimoine/mes-interventions?v=1': () => ({ corps: [] }),
      'POST /api/patrimoine/interventions': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/patrimoine/mes-biens')
    await screen.findByText('Ordinateur portable Dell Latitude')
    await u.click(screen.getAllByRole('button', { name: 'Signaler un problème' })[1])
    await u.type(screen.getByLabelText('Objet'), "L'écran reste noir")
    await u.click(screen.getByLabelText(/Urgent/))
    await u.click(screen.getByRole('button', { name: 'Envoyer la demande' }))
    expect(await screen.findByText(/Demande envoyée/)).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/patrimoine/interventions')?.corps).toEqual({
      bienId: 12,
      domaine: null,
      objet: "L'écran reste noir",
      description: null,
      urgente: true,
    })
  })

  it("vérifie le fichier avant d'importer l'inventaire", async () => {
    const verifie: RapportImport = { lignes: 2, simulation: true, numerosCrees: [], affectations: 0, erreurs: [] }
    const importe: RapportImport = { ...verifie, simulation: false, numerosCrees: ['INV-1', 'INV-2'], affectations: 1 }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['PATRIMOINE_INFORMATIQUE_GERER']) }),
      'POST /api/patrimoine/imports?simulation=true': () => ({ corps: verifie }),
      'POST /api/patrimoine/imports?simulation=false': () => ({ corps: importe }),
    })
    const u = userEvent.setup()
    afficher('/patrimoine/import')
    const importer = await screen.findByRole('button', { name: 'Importer' })
    expect(importer).toBeDisabled()
    await u.upload(screen.getByLabelText('Fichier Excel (.xlsx)'), new File(['x'], 'inventaire.xlsx'))
    await u.click(screen.getByRole('button', { name: 'Vérifier' }))
    expect(await screen.findByText(/2 lignes vérifiées, aucune erreur/)).toBeInTheDocument()
    await u.click(importer)
    expect(await screen.findByText(/2 biens créés, dont 1 affecté/)).toBeInTheDocument()
    expect(appels.map((a) => a.cle)).toContain('POST /api/patrimoine/imports?simulation=false')
  })

  it("enregistre la restitution d'un bien confié", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['PATRIMOINE_INFORMATIQUE_GERER']) }),
      'GET /api/patrimoine/biens/12?v=0': () => ({ corps: fiche }),
      'GET /api/patrimoine/biens/12/maintenances?v=0': () => ({ corps: [] }),
      'GET /api/patrimoine/biens/12/factures': () => ({ corps: [] }),
      'GET /api/patrimoine/biens/12/interventions?v=0': () => ({ corps: [] }),
      'POST /api/patrimoine/affectations/3/restitution': () => ({ corps: {} }),
      'GET /api/patrimoine/biens/12?v=1': () => ({ corps: { ...fiche, affectationEnCours: null } }),
      'GET /api/patrimoine/biens/12/maintenances?v=1': () => ({ corps: [] }),
      'GET /api/patrimoine/biens/12/interventions?v=1': () => ({ corps: [] }),
    })
    const u = userEvent.setup()
    afficher('/patrimoine/biens/12')
    expect((await screen.findAllByText('Marie Pierre (M-001)')).length).toBeGreaterThan(0)
    expect(screen.getByRole('img', { name: /Code QR/ })).toHaveAttribute('src', '/api/patrimoine/biens/12/qr')
    await u.click(screen.getByRole('button', { name: 'Enregistrer la restitution' }))
    await u.type(screen.getByLabelText('État au retour'), 'Bon état')
    await u.click(screen.getByRole('button', { name: 'Enregistrer' }))
    expect(await screen.findByText('Non affecté.')).toBeInTheDocument()
    const envoi = appels.find((a) => a.cle === 'POST /api/patrimoine/affectations/3/restitution')?.corps as Record<string, unknown>
    expect(envoi.observations).toBe('Bon état')
  })

  it("choisit l'agent dans un seul champ pour lui confier un bien", async () => {
    const marie = { id: 9, matricule: 'M-001', nomComplet: 'Marie Pierre', direction: 'Service informatique' }
    const jean = { id: 10, matricule: 'M-002', nomComplet: 'Jean Louis', direction: null }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['PATRIMOINE_INFORMATIQUE_GERER']) }),
      'GET /api/patrimoine/biens/12?v=0': () => ({ corps: { ...fiche, affectationEnCours: null } }),
      'GET /api/patrimoine/biens/12/maintenances?v=0': () => ({ corps: [] }),
      'GET /api/patrimoine/biens/12/factures': () => ({ corps: [] }),
      'GET /api/patrimoine/biens/12/interventions?v=0': () => ({ corps: [] }),
      // La recherche passe par le Patrimoine : ses gestionnaires n'ont aucun droit sur les véhicules.
      'GET /api/patrimoine/agents?q=': () => ({ corps: [jean, marie] }),
      'GET /api/patrimoine/agents?q=mar': () => ({ corps: [marie] }),
      'POST /api/patrimoine/biens/12/affectations': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/patrimoine/biens/12')
    await u.click(await screen.findByRole('button', { name: 'Affecter' }))
    expect(screen.queryByText(/Rechercher un agent/)).not.toBeInTheDocument()
    await u.type(screen.getByRole('combobox', { name: /^Agent/ }), 'mar')
    await vi.waitFor(() => expect(screen.queryByText('Jean Louis (M-002)')).not.toBeInTheDocument())
    await u.click(await screen.findByRole('option', { name: /Marie Pierre/ }))
    await u.click(screen.getByRole('button', { name: 'Enregistrer' }))
    await vi.waitFor(() => {
      const envoi = appels.find((a) => a.cle === 'POST /api/patrimoine/biens/12/affectations')?.corps as Record<string, unknown>
      expect(envoi).toMatchObject({ type: 'AGENT', beneficiaireId: 9 })
    })
  })

  it('joint la facture manquante depuis la page des factures', async () => {
    const achat = { objet: 'LICENCE', id: 8, bienId: null, reference: 'CT-1', libelle: 'Antivirus', date: '2026-12-01', fournisseur: 'Info Plus', montant: 9000, factures: 0, modifiable: true }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['PATRIMOINE_INFORMATIQUE_GERER']) }),
      'GET /api/patrimoine/achats?sansFacture=false&page=0&taille=50': () => ({ corps: { elements: [achat], total: 1, page: 0, pages: 1 } }),
      'GET /api/patrimoine/licences/8/factures': () => ({ corps: [] }),
      'POST /api/patrimoine/licences/8/factures': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/patrimoine/factures')
    await u.click(await screen.findByRole('button', { name: 'Joindre la facture' }))
    await u.upload(await screen.findByLabelText(/Ajouter la facture/), new File(['%PDF'], 'facture.pdf', { type: 'application/pdf' }))
    await vi.waitFor(() => expect(appels.map((a) => a.cle)).toContain('POST /api/patrimoine/licences/8/factures'))
  })
})
