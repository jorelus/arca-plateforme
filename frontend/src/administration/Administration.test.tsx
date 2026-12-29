import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { ordonnerEnArbre } from '../composants/arbre.ts'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { DirectionVue } from './types.ts'

/** Session simulée, avec les permissions voulues. */
const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 1, identifiant: 'admin', nomComplet: 'Admin ARCA', directionId: 1, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

/** Entité d'organigramme simulée. */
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

/** Petit organigramme d'essai, avec un service retiré. */
const DIRECTIONS = [
  dir(10, 'CA', 'CONSEIL_ADMINISTRATION', null),
  dir(1, 'DG', 'DIRECTION_GENERALE', 10),
  dir(3, 'DJ', 'DIRECTION', 1),
  dir(2, 'DAF', 'DIRECTION', 1),
  dir(4, 'SL', 'SERVICE', 2),
  dir(5, 'ANC', 'SERVICE', 2, false),
]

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
    const arbre = await screen.findByRole('list', { name: "Entités de l'organigramme" })
    const lignes = within(arbre).getAllByRole('listitem').map((l) => l.textContent)
    expect(lignes[0]).toContain('Libellé CA')
    expect(lignes[1]).toContain('Libellé DG')
    expect(lignes[2]).toContain('Libellé DAF')
    expect(lignes[3]).toContain('Libellé SL')
    expect(lignes[4]).toContain('Libellé DJ')
    expect(screen.queryByText('Libellé ANC')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Modifier' })).not.toBeInTheDocument()

    await userEvent.click(screen.getByLabelText('Afficher les entités retirées'))
    expect(within(arbre).getByText('Libellé ANC')).toBeInTheDocument()
  })

  it('replie une branche et retrouve une entité par la recherche', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE']) }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
    })
    afficher('/administration/organigramme')
    const arbre = await screen.findByRole('list', { name: "Entités de l'organigramme" })
    await userEvent.click(within(arbre).getByRole('button', { name: 'Replier Libellé DAF' }))
    expect(within(arbre).queryByText('Libellé SL')).not.toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Rechercher une entité'), 'sl')
    expect(within(arbre).getByText('Libellé SL')).toBeInTheDocument()
    expect(within(arbre).queryByText('Libellé DJ')).not.toBeInTheDocument()
    expect(screen.getByText('1 entité trouvée')).toBeInTheDocument()
  })

  it('propose une direction ou une unité sous la DG, et une section sous un service', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE', 'SOCLE_ORGANIGRAMME_GERER']) }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
    })
    afficher('/administration/organigramme')
    // La fiche de la DG s'ouvre d'emblée.
    const dg = await screen.findByRole('complementary', { name: 'Fiche : Libellé DG' })
    expect(within(dg).getByRole('button', { name: 'Ajouter direction' })).toBeInTheDocument()
    expect(within(dg).getByRole('button', { name: 'Ajouter unité' })).toBeInTheDocument()
    expect(within(dg).queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
    // Le conseil et la DG ne se retirent pas ; rien ne s'ajoute sous le conseil (D-55).
    const arbre = screen.getByRole('list', { name: "Entités de l'organigramme" })
    await userEvent.click(within(arbre).getByText('Libellé CA'))
    const ca = screen.getByRole('complementary', { name: 'Fiche : Libellé CA' })
    expect(within(ca).queryByRole('button', { name: /Ajouter/ })).not.toBeInTheDocument()
    expect(within(ca).queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
    expect(within(ca).getByRole('button', { name: 'Modifier' })).toBeInTheDocument()

    await userEvent.click(within(arbre).getByText('Libellé SL'))
    const sl = screen.getByRole('complementary', { name: 'Fiche : Libellé SL' })
    await userEvent.click(within(sl).getByRole('button', { name: 'Ajouter section' }))
    const dialogue = screen.getByRole('dialog', { name: 'Nouvelle section' })
    // Aperçu du code automatique : code du service + numéro (ni sigle ni libellé).
    await userEvent.type(within(dialogue).getByLabelText(/Libellé/), 'Section des paiements')
    expect(within(dialogue).getByText('SL-01')).toBeInTheDocument()
  })

  it('empêche de retirer une entité qui a encore des entités rattachées', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ORGANIGRAMME_LIRE', 'SOCLE_ORGANIGRAMME_GERER']) }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
    })
    afficher('/administration/organigramme')
    const arbre = await screen.findByRole('list', { name: "Entités de l'organigramme" })
    await userEvent.click(within(arbre).getByText('Libellé DAF'))
    const fiche = screen.getByRole('complementary', { name: 'Fiche : Libellé DAF' })
    await userEvent.click(within(fiche).getByRole('button', { name: 'Retirer' }))
    const dialogue = screen.getByRole('dialog', { name: 'Retirer « Libellé DAF »' })
    expect(within(dialogue).getByText(/Libellé SL/)).toBeInTheDocument()
    expect(within(dialogue).getByRole('button', { name: 'Retirer' })).toBeDisabled()
  })

  it('montre une seule fois le mot de passe provisoire après la création du compte', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs?page=0&taille=25&statut=ACTIF': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/utilisateurs/mise-en-service': () => ({ corps: { sansDossierPermis: true } }),
      'POST /api/utilisateurs': () => ({
        statut: 201,
        corps: { utilisateur: { id: 9, identifiant: 'mjoseph' }, motDePasseProvisoire: 'Kp7mQ2xR9tLw' },
      }),
    })
    afficher('/administration/comptes')
    await userEvent.click(await screen.findByRole('button', { name: 'Nouveau compte' }))
    const dialogue = screen.getByRole('dialog', { name: 'Nouveau compte' })
    await userEvent.click(await within(dialogue).findByLabelText(/Premier compte de la RH/))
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

  it("fait revoir les rôles d'un agent muté, jusqu'à la confirmation", async () => {
    let revue: object | null = {
      depuis: '2026-12-28T15:00:00Z', ancienneDirection: 'Service Comptabilité', entitesDirigees: ['Service Comptabilité'],
    }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_ROLE_ATTRIBUER', 'SOCLE_ORGANIGRAMME_LIRE']),
      }),
      'GET /api/directions': () => ({ corps: DIRECTIONS }),
      'GET /api/utilisateurs/8': () => ({
        corps: {
          utilisateur: {
            id: 8, identifiant: 'amute', sourceAuth: 'LOCAL', nom: 'Muté', prenom: 'Anne', courriel: null, telephone: null,
            fonction: null, directionId: 3, directionLibelle: 'Direction juridique', statut: 'ACTIF',
            doitChangerMotDePasse: false, verrouille: false, doubleAuthentification: true, derniereConnexion: null, version: 0,
          },
          roles: [{
            id: 18, roleId: 2, roleCode: 'CHEF_SERVICE', roleLibelle: 'Chef de service', directionId: 4,
            directionLibelle: 'Service Comptabilité', inclutSousDirections: true, dateDebut: '2026-01-01', dateFin: null,
            motif: null, retiree: false,
          }],
          photoVersion: null,
          revue,
        },
      }),
      'POST /api/utilisateurs/8/roles/revue': () => {
        revue = null
        return { corps: {} }
      },
    })
    afficher('/administration/comptes/8')
    expect(await screen.findByText(/Rôles à revoir : mutation de Service Comptabilité à Direction juridique/)).toBeInTheDocument()
    expect(screen.getByText(/Toujours responsable dans l'/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Garder les rôles qui restent' }))
    expect(await screen.findByText('Rôles vérifiés : ceux qui restent sont gardés.')).toBeInTheDocument()
    expect(screen.queryByText(/Rôles à revoir :/)).not.toBeInTheDocument()
    expect(appels.some((a) => a.cle === 'POST /api/utilisateurs/8/roles/revue')).toBe(true)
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
  it("affiche l'accueil de l'administrateur : comptes à surveiller, double authentification et journal", async () => {
    const ilYASeptJours = new Date(Date.now() - 7 * 86_400_000).toLocaleDateString('en-CA', {
      timeZone: 'America/Port-au-Prince',
    })
    const vide = { total: 0, lignes: [] }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['SOCLE_UTILISATEUR_LIRE', 'SOCLE_UTILISATEUR_GERER', 'SOCLE_AUDIT_LIRE', 'SOCLE_ROLE_LIRE']),
      }),
      'GET /api/administration/tableau-de-bord': () => ({
        corps: {
          date: '2026-12-14',
          actifs: 42,
          suspendus: 2,
          desactives: 5,
          verrouilles: { total: 1, lignes: [{ utilisateurId: 8, nom: 'Marie Pierre', detail: 'mpierre' }] },
          motsDePasseProvisoires: { total: 3, lignes: [{ utilisateurId: 9, nom: 'Luc Jean', detail: 'ljean' }] },
          jamaisConnectes: vide,
          dormants: vide,
          sansRole: vide,
          rolesAEcheance: vide,
          rolesARevoir: { total: 1, lignes: [{ utilisateurId: 8, nom: 'Anne Muté', detail: 'de Stock à Archives, le 28/12/2026' }] },
          administrateurs: [
            { utilisateurId: 1, nom: 'Admin ARCA', roles: 'Administrateur de la plateforme', totpActif: true, derniereConnexion: null },
            { utilisateurId: 2, nom: 'Paul Joseph', roles: 'Administrateur de la plateforme', totpActif: false, derniereConnexion: null },
          ],
          titulairesParRole: [{ cle: 'ADMIN_PLATEFORME', libelle: 'Administrateur de la plateforme', nombre: 2 }],
          parSource: [{ cle: 'LOCAL', libelle: 'LOCAL', nombre: 42 }],
        },
      }),
      'GET /api/rh/comptes/agents-sans-compte': () => ({
        corps: [{ id: 4, nom: 'Desir', prenom: 'Anne', direction: 'DAF' }],
      }),
      'GET /api/rh/comptes/a-desactiver': () => ({
        corps: [{ utilisateurId: 9, nom: 'Luc Parti', dateDepart: '2026-12-15' }],
      }),
      [`GET /api/journal?action=ECHEC_CONNEXION&du=${ilYASeptJours}&taille=5`]: () => ({
        corps: { lignes: [], total: 0, page: 0, taille: 5 },
      }),
      'GET /api/journal?taille=8': () => ({
        corps: {
          lignes: [
            {
              id: 1,
              horodatage: '2026-12-14T15:00:00Z',
              utilisateurId: 1,
              identifiant: 'admin',
              adresseIp: null,
              module: 'SOCLE',
              action: 'ATTRIBUTION_ROLE',
              entiteType: null,
              entiteId: null,
              resume: 'Rôle attribué à ljean',
              valeursAvant: null,
              valeursApres: null,
              resultat: 'SUCCES',
            },
          ],
          total: 1,
          page: 0,
          taille: 8,
        },
      }),
    })
    afficher('/')
    expect(await screen.findByRole('heading', { name: 'Administration du système' })).toBeInTheDocument()
    expect(screen.getByText('mots de passe provisoires non changés').previousSibling).toHaveTextContent('3')
    expect(screen.getByText('administrateurs sans double authentification').previousSibling).toHaveTextContent('1')
    expect(screen.getByRole('link', { name: 'Marie Pierre' })).toHaveAttribute('href', '/administration/comptes/8')
    expect(screen.getByText('non configurée')).toBeInTheDocument()
    expect(await screen.findByText('Anne Desir')).toBeInTheDocument()
    expect(await screen.findByText('– Rôle attribué à ljean')).toBeInTheDocument()
    expect(screen.getByText('Aucun échec de connexion.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Anne Muté' })).toHaveAttribute('href', '/administration/comptes/8')
    expect(await screen.findByRole('link', { name: 'Luc Parti' })).toHaveAttribute('href', '/administration/comptes/9')
    // RG-20 : aucun appel aux dossiers du personnel eux-mêmes.
    expect(appels.some((a) => a.cle.includes('/api/rh/agents') || a.cle.includes('/api/rh/tableau-de-bord'))).toBe(false)
  })
})
