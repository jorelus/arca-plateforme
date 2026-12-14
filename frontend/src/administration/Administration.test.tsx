import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { ordonnerEnArbre } from '../composants/arbre.ts'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { DirectionVue } from './types.ts'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 1, identifiant: 'admin', nomComplet: 'Admin ARCA', directionId: 1, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

const dir = (id: number, code: string, type: DirectionVue['type'], parentId: number | null, actif = true): DirectionVue => ({
  id,
  code,
  libelle: 'Libellé ' + code,
  sigle: null,
  type,
  parentId,
  responsableId: null,
  titreResponsable: '',
  departement: null,
  localite: null,
  actif,
  dateDebut: '2026-01-01',
  dateFin: actif ? null : '2026-06-30',
  version: 0,
})

const DIRECTIONS = [
  dir(10, 'CA', 'CONSEIL_ADMINISTRATION', null),
  dir(1, 'DG', 'DIRECTION_GENERALE', 10),
  dir(3, 'DJ', 'DIRECTION', 1),
  dir(2, 'DAF', 'DIRECTION', 1),
  dir(4, 'SL', 'SERVICE', 2),
  dir(5, 'ANC', 'SERVICE', 2, false),
]

function afficher(chemin: string) {
  render(
    <MemoryRouter initialEntries={[chemin]}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('Administration', () => {
  it("n'affiche que les entrées de menu permises", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE']) }) })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Organigramme' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Comptes' })).not.toBeInTheDocument()
  })

  it('refuse une page sans la permission', async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: session([]) }) })
    afficher('/administration/comptes')
    expect(await screen.findByRole('heading', { name: 'Page introuvable' })).toBeInTheDocument()
  })

  it("range l'organigramme en arbre et masque les entités retirées", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE']) }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
    })
    afficher('/administration/organigramme')
    await screen.findByText('Libellé DAF')
    const lignes = screen.getAllByRole('listitem').map((l) => l.textContent)
    expect(lignes[0]).toContain('Libellé CA')
    expect(lignes[1]).toContain('Libellé DG')
    expect(lignes[2]).toContain('Libellé DAF')
    expect(lignes[3]).toContain('Libellé SL')
    expect(lignes[4]).toContain('Libellé DJ')
    expect(screen.queryByText('Libellé ANC')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Modifier' })).not.toBeInTheDocument()

    await userEvent.click(screen.getByLabelText('Afficher les entités retirées'))
    expect(screen.getByText('Libellé ANC')).toBeInTheDocument()
  })

  it('propose une direction ou une unité sous la DG, et une section sous un service', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE', 'SOCLE_ORGANIGRAMME_GERER']) }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
    })
    afficher('/administration/organigramme')
    const dg = (await screen.findByText('Libellé DG')).closest('li')!
    expect(within(dg).getByRole('button', { name: 'Ajouter direction' })).toBeInTheDocument()
    expect(within(dg).getByRole('button', { name: 'Ajouter unité' })).toBeInTheDocument()
    // Le conseil et la DG ne se retirent pas ; rien ne s'ajoute sous le conseil (D-55).
    const ca = screen.getByText('Libellé CA').closest('li')!
    expect(within(ca).queryByRole('button', { name: /Ajouter/ })).not.toBeInTheDocument()
    expect(within(ca).queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
    expect(within(ca).getByRole('button', { name: 'Modifier' })).toBeInTheDocument()
    expect(within(dg).queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
    const sl = screen.getByText('Libellé SL').closest('li')!
    await userEvent.click(within(sl).getByRole('button', { name: 'Ajouter section' }))
    expect(screen.getByRole('heading', { name: 'Nouvelle section' })).toBeInTheDocument()
  })

  it('montre une seule fois le mot de passe provisoire après la création du compte', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs?page=0&taille=25&statut=ACTIF': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'POST /api/utilisateurs': () => ({
        statut: 201,
        corps: { utilisateur: { id: 9, identifiant: 'mjoseph' }, motDePasseProvisoire: 'Kp7mQ2xR9tLw' },
      }),
    })
    afficher('/administration/comptes')
    await userEvent.click(await screen.findByRole('button', { name: 'Nouveau compte' }))
    const dialogue = screen.getByRole('dialog', { name: 'Nouveau compte' })
    await userEvent.click(within(dialogue).getByLabelText(/Compte sans dossier du personnel/))
    await userEvent.type(within(dialogue).getByLabelText('Nom'), 'Joseph')
    await userEvent.type(within(dialogue).getByLabelText('Prénom'), 'Marie')
    await userEvent.type(within(dialogue).getByLabelText('Identifiant de connexion'), 'mjoseph')
    // Aucun compte ne se rattache au Conseil d'administration (D-55).
    expect(within(dialogue).getByRole('option', { name: /Libellé CA/ })).toBeDisabled()
    await userEvent.selectOptions(within(dialogue).getByLabelText('Rattachement'), '4')
    await userEvent.click(within(dialogue).getByRole('button', { name: 'Créer le compte' }))

    expect(await screen.findByText('Kp7mQ2xR9tLw')).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/utilisateurs')?.corps).toMatchObject({
      identifiant: 'mjoseph',
      directionId: 4,
    })
    await userEvent.click(screen.getByRole('button', { name: "J'ai noté le mot de passe" }))
    expect(screen.queryByText('Kp7mQ2xR9tLw')).not.toBeInTheDocument()
  })

  it('ouvre le compte d’un agent à partir de son dossier du personnel, sans ressaisir sa fiche', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs?page=0&taille=25&statut=ACTIF': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/comptes/agents-sans-compte': () => ({
        corps: [{ id: 5, matricule: 'PIEM-00012', nom: 'Pierre', prenom: 'Marie', poste: 'Comptable', directionId: 4,
          direction: 'Comptabilité', courriel: 'mpierre@arca.ht', telephone: '+509 3700 0000' }],
      }),
      'POST /api/rh/comptes/agents/5': () => ({
        statut: 201,
        corps: { utilisateurId: 9, identifiant: 'mpierre', motDePasseProvisoire: 'Kp7mQ2xR9tLw' },
      }),
    })
    afficher('/administration/comptes')
    await userEvent.click(await screen.findByRole('button', { name: 'Nouveau compte' }))
    const dialogue = screen.getByRole('dialog', { name: 'Nouveau compte' })
    await userEvent.selectOptions(within(dialogue).getByLabelText('Agent (dossier du personnel)'),
      await within(dialogue).findByRole('option', { name: /Pierre Marie \(PIEM-00012\)/ }))
    expect(within(dialogue).getByText('Comptable')).toBeInTheDocument()
    expect(within(dialogue).queryByLabelText('Fonction')).not.toBeInTheDocument()
    expect(within(dialogue).queryByLabelText('Rattachement')).not.toBeInTheDocument()
    await userEvent.type(within(dialogue).getByLabelText('Identifiant de connexion'), 'mpierre')
    await userEvent.click(within(dialogue).getByRole('button', { name: 'Créer le compte' }))

    expect(await screen.findByText('Kp7mQ2xR9tLw')).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/rh/comptes/agents/5')?.corps).toEqual({ identifiant: 'mpierre' })
  })

  it("ne propose pas à l'administrateur de modifier ses propres rôles", async () => {
    const compte = (id: number, identifiant: string) => ({
      utilisateur: {
        id, identifiant, sourceAuth: 'LOCAL', nom: 'Nom', prenom: 'Prénom', courriel: null, telephone: null,
        fonction: null, directionId: 1, directionLibelle: 'Libellé DG', statut: 'ACTIF', doitChangerMotDePasse: false,
        verrouille: false, doubleAuthentification: true, derniereConnexion: null, version: 0,
      },
      roles: [{
        id: 10 + id, roleId: 1, roleCode: 'ADMIN_PLATEFORME', roleLibelle: 'Administrateur de la plateforme',
        directionId: null, directionLibelle: null, inclutSousDirections: true, dateDebut: '2026-01-01', dateFin: null,
        motif: null, retiree: false,
      }],
    })
    serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ROLE_ATTRIBUER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs/1': () => ({ corps: compte(1, 'admin') }),
    })
    afficher('/administration/comptes/1')
    expect(await screen.findByText(/ne peuvent être modifiés que par un autre administrateur/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Attribuer un rôle' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
  })

  it("voit la plateforme comme un agent, avec un bandeau pour revenir à son compte", async () => {
    const agent = {
      utilisateur: {
        id: 7, identifiant: 'mpierre', sourceAuth: 'LOCAL', nom: 'Pierre', prenom: 'Marie', courriel: null,
        telephone: null, fonction: null, directionId: 2, directionLibelle: 'Libellé DAF', statut: 'ACTIF',
        doitChangerMotDePasse: false, verrouille: false, doubleAuthentification: false, derniereConnexion: null,
        version: 0,
      },
      roles: [],
    }
    const vueAgent = {
      connecte: true,
      etape: null,
      utilisateur: { id: 7, identifiant: 'mpierre', nomComplet: 'Marie Pierre', directionId: 2, roles: [], permissions: ['STOCK_CATALOGUE_LIRE'] },
      dureeInactiviteMax: 1800,
      apercuPar: 'admin',
    }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs/7': () => ({ corps: agent }),
      'POST /api/utilisateurs/7/apercu': () => ({ corps: vueAgent }),
      'POST /api/apercu/fin': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/utilisateurs?page=0&taille=25&statut=ACTIF': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
    })
    afficher('/administration/comptes/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Voir comme cet agent' }))

    const bandeau = await screen.findByRole('status')
    expect(bandeau).toHaveTextContent('Vous voyez la plateforme comme Marie Pierre (mpierre), en lecture seule')
    const menu = screen.getByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Catalogue' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Comptes' })).not.toBeInTheDocument()

    await userEvent.click(within(bandeau).getByRole('button', { name: 'Revenir à mon compte' }))
    expect(await within(menu).findByRole('link', { name: 'Comptes' })).toBeInTheDocument()
    expect(screen.queryByText(/Vous voyez la plateforme comme/)).not.toBeInTheDocument()
    expect(appels.map((a) => a.cle)).toContain('POST /api/apercu/fin')
  })
})

describe('ordonnerEnArbre', () => {
  it('donne le niveau de chaque entité', () => {
    expect(ordonnerEnArbre(DIRECTIONS.filter((d) => d.actif)).map((e) => `${e.direction.code}:${e.niveau}`)).toEqual([
      'CA:0',
      'DG:1',
      'DAF:2',
      'SL:3',
      'DJ:2',
    ])
  })
})
