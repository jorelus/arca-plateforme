import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { DemandePoste, LignePoste, TableauPostes } from './postes.ts'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

function afficher(chemin: string) {
  render(
    <MemoryRouter initialEntries={[chemin]}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

const ligne = (modifs: Partial<LignePoste>): LignePoste => ({
  id: 1, directionId: 4, direction: 'Service de la comptabilité', intitule: 'Comptable', autresIntitules: ['Aide-comptable'],
  categorie: 'B', profil: null, prevus: 3, occupes: 2, vacants: 1, bientotLibres: 1, demandes: 0,
  occupants: [
    { agentId: 5, nom: 'Marie Pierre', bientotLibre: true, libreLe: '2027-02-28', raison: 'DEPART' },
    { agentId: 6, nom: 'Jean Louis', bientotLibre: false, libreLe: null, raison: null },
  ],
  version: 2, ...modifs,
})

/** Une direction, son service, et un poste d'une autre direction inscrit au dossier sans être prévu. */
const tableau: TableauPostes = {
  lignes: [
    ligne({}),
    ligne({ id: 2, directionId: 9, direction: 'Direction juridique', intitule: 'Juriste', autresIntitules: [], prevus: 1, occupes: 1, vacants: 0, bientotLibres: 0, occupants: [] }),
    ligne({ id: null, directionId: 9, direction: 'Direction juridique', intitule: 'Juriste sénior', autresIntitules: [], categorie: null, prevus: 0, occupes: 1, vacants: 0, bientotLibres: 0, occupants: [], version: null }),
  ],
  sansPoste: [{ agentId: 8, nom: 'Paul Antoine' }],
}
const entites = [
  { id: 3, code: 'DIR-01', libelle: 'Direction administrative', type: 'DIRECTION', parentId: null },
  { id: 4, code: 'DIR-01-S01', libelle: 'Service de la comptabilité', type: 'SERVICE', parentId: 3 },
  { id: 9, code: 'DIR-02', libelle: 'Direction juridique', type: 'DIRECTION', parentId: null },
]

const aucuneAction = {
  modifier: false, verifier: false, decider: false, reserver: false, leverReserve: false, reviser: false, transmettre: false, pourvoir: false,
}
const demande = (actions: Partial<DemandePoste['actions']>, modifs: Partial<DemandePoste> = {}): DemandePoste => ({
  id: 12, directionId: 4, direction: 'Service de la comptabilité', nature: 'POURVOIR', postePrevuId: 1, intitule: 'Comptable',
  nombre: 1, motif: 'Départ en février', profil: 'Licence en comptabilité', etat: 'DEMANDEE', demandeePar: 'Rose Michel',
  demandeeLe: '2026-12-29T14:00:00Z', verifieePar: null, verifieeLe: null, recrutement: null, budgetPrevu: null, avisRh: null,
  reserveePar: null, decidePar: null, decideLe: null, decideA: null, motifRefus: null, motifRevision: null, omrhLe: null,
  omrhReference: null, pourvueLe: null, retenus: [], version: 0, ...modifs, actions: { ...aucuneAction, ...actions },
})

const routes = (permissions: string[], demandes: DemandePoste[] = []) => ({
  'GET /api/auth/session': () => ({ corps: session(permissions) }),
  'GET /api/rh/postes': () => ({ corps: tableau }),
  'GET /api/rh/entites': () => ({ corps: entites }),
  'GET /api/rh/demandes-poste': () => ({ corps: demandes }),
  'GET /api/rh/demandes-poste/entites': () => ({ corps: [entites[1]] }),
})

afterEach(() => vi.unstubAllGlobals())

describe('Postes', () => {
  it("enregistre la décision signée sur papier par l'intérimaire du DG, avec le document", async () => {
    const papier = { nom: 'Paul Michel', fonction: 'Directeur général du Trésor, MEF', du: '2027-01-11', au: '2027-01-15' }
    const demandes = [
      demande({ papier }, { etat: 'VERIFIEE' }),
      demande({}, {
        id: 13, etat: 'ACCORDEE', decideA: 'INTERIM', decidePar: 'Rose Michel', decideLe: '2027-01-13T14:00:00Z',
        papier: { signataire: 'Paul Michel, MEF', signeeLe: '2027-01-12', enregistreePar: 'Rose Michel', enregistreeLe: '2027-01-13T14:00:00Z' },
      }),
    ]
    const appels = serveurFactice({
      ...routes(['RH_POSTE_CONSULTER', 'RH_POSTE_VERIFIER'], demandes),
      'POST /api/rh/demandes-poste/12/decision-papier': () => ({ statut: 204 }),
    })
    const u = userEvent.setup()
    afficher('/rh/postes?onglet=demandes')
    if (!screen.queryByText("Décision de l'intérimaire du DG")) await u.click(await screen.findByRole('tab', { name: /Demandes/ }))
    expect(await screen.findByText("Décision de l'intérimaire du DG")).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voir le document signé' })).toHaveAttribute('href', '/api/rh/demandes-poste/13/decision-papier')

    await u.click(screen.getByRole('button', { name: 'Enregistrer la décision signée sur papier' }))
    const dialogue = screen.getByRole('dialog')
    const date = within(dialogue).getByLabelText(/Date de la signature/)
    expect(date).toHaveAttribute('min', '2027-01-11')
    expect(date).toHaveAttribute('max', '2027-01-15')
    await u.click(within(dialogue).getByLabelText('Refusée'))
    await u.type(within(dialogue).getByLabelText(/Motif/), 'Budget épuisé')
    await u.type(date, '2027-01-12')
    await u.click(within(dialogue).getByRole('button', { name: 'Enregistrer la décision' }))
    expect(appels.some((a) => a.cle.startsWith('POST'))).toBe(false) // pas de décision sans document
    await u.upload(within(dialogue).getByLabelText(/Document signé/), new File(['%PDF'], 'decision.pdf', { type: 'application/pdf' }))
    // jsdom croit toujours vide un champ de fichier obligatoire : le formulaire est envoyé directement.
    fireEvent.submit(dialogue.querySelector('form')!)
    expect(await screen.findByText(/Décision enregistrée/)).toBeInTheDocument()
    const corps = appels.find((a) => a.cle.startsWith('POST'))!.corps as FormData
    expect(corps.get('accorder')).toBe('false')
    expect(corps.get('signeeLe')).toBe('2027-01-12')
    expect(corps.get('motif')).toBe('Budget épuisé')
    expect(corps.get('fichier')).toBeInstanceOf(File)
  })

  it('ne montre que les postes vacants à un agent sans droit', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/postes/vacants': () => ({
        corps: [{ direction: 'Service de la comptabilité', intitule: 'Comptable', categorie: 'B', profil: null, vacants: 1 }],
      }),
    })
    afficher('/rh/postes')
    expect(await screen.findByRole('cell', { name: 'Comptable' })).toBeInTheDocument()
    expect(screen.queryByRole('tab')).not.toBeInTheDocument()
  })

  it('compte les places et filtre par direction, services compris', async () => {
    serveurFactice(routes(['RH_POSTE_CONSULTER']))
    const u = userEvent.setup()
    afficher('/rh/postes')
    const rangee = (await screen.findByText('Comptable')).closest('tr')!
    expect(within(rangee).getByText(/départ le 28\/02\/2027|départ le 28 févr/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Modifier' })).not.toBeInTheDocument()
    await u.selectOptions(screen.getByLabelText(/Direction ou service/), '3')
    expect(screen.getByText('Comptable')).toBeInTheDocument()
    expect(screen.queryByText('Juriste')).not.toBeInTheDocument()
  })

  it('rattache un poste écrit autrement sans perdre les anciens intitulés', async () => {
    const appels = serveurFactice({
      ...routes(['RH_POSTE_CONSULTER', 'RH_POSTE_GERER']),
      'PUT /api/rh/postes/2': () => ({ corps: tableau.lignes[1] }),
    })
    const u = userEvent.setup()
    afficher('/rh/postes')
    await u.click(await screen.findByRole('button', { name: 'Rattacher' }))
    const dialogue = screen.getByRole('dialog')
    await u.selectOptions(within(dialogue).getByLabelText(/Poste prévu/), '2')
    await u.click(within(dialogue).getByRole('button', { name: 'Rattacher' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle.startsWith('PUT'))?.corps).toMatchObject({
        intitule: 'Juriste', nombre: 1, version: 2, autresIntitules: ['Juriste sénior'],
      }),
    )
  })

  it("ouvre la demande depuis l'avis de poste vacant et l'envoie à la RH", async () => {
    const appels = serveurFactice({
      ...routes(['RH_POSTE_CONSULTER', 'RH_POSTE_DEMANDER']),
      'POST /api/rh/demandes-poste': () => ({ statut: 201, corps: demande({}) }),
    })
    const u = userEvent.setup()
    afficher('/rh/postes?demander=1')
    const dialogue = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialogue).getByLabelText(/Poste à pourvoir/)).toHaveValue('1'))
    await u.type(within(dialogue).getByLabelText(/Motif/), 'Départ en février')
    await u.type(within(dialogue).getByLabelText(/Profil recherché/), 'Licence')
    await u.click(within(dialogue).getByRole('button', { name: 'Envoyer à la RH' }))
    expect(await screen.findByText(/Demande envoyée à la RH/)).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/rh/demandes-poste')?.corps).toMatchObject({
      nature: 'POURVOIR', postePrevuId: 1, nombre: 1, motif: 'Départ en février', profil: 'Licence',
    })
  })

  it('fait vérifier la demande par la RH', async () => {
    const appels = serveurFactice({
      ...routes(['RH_POSTE_CONSULTER'], [demande({ verifier: true })]),
      'POST /api/rh/demandes-poste/12/verification': () => ({ corps: demande({}) }),
    })
    const u = userEvent.setup()
    afficher('/rh/postes?vue=demandes')
    await u.click(await screen.findByRole('button', { name: 'Vérifier' }))
    const dialogue = screen.getByRole('dialog')
    await u.selectOptions(within(dialogue).getByLabelText(/Recrutement proposé/), 'EXTERNE')
    await u.selectOptions(within(dialogue).getByLabelText(/budget/), 'non')
    await u.click(within(dialogue).getByRole('button', { name: /Transmettre/ }))
    await screen.findByText(/la Direction générale est prévenue/)
    expect(appels.find((a) => a.cle.endsWith('/verification'))?.corps).toEqual({
      accepter: true, recrutement: 'EXTERNE', budgetPrevu: false, avis: null,
    })
  })

  it('signale au DG un budget non prévu et envoie son refus motivé', async () => {
    const verifiee = demande({ decider: true, reserver: true }, {
      etat: 'VERIFIEE', recrutement: 'EXTERNE', budgetPrevu: false, verifieePar: 'Anne Jean', verifieeLe: '2026-12-29T15:00:00Z',
    })
    const appels = serveurFactice({
      ...routes(['RH_POSTE_CONSULTER'], [verifiee]),
      'POST /api/rh/demandes-poste/12/decision': () => ({ corps: verifiee }),
    })
    const u = userEvent.setup()
    afficher('/rh/postes?vue=demandes')
    expect(await screen.findByText("L'argent n'est pas prévu au budget.")).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Refuser' }))
    const dialogue = screen.getByRole('dialog')
    await u.type(within(dialogue).getByLabelText(/Motif/), 'Budget épuisé')
    await u.click(within(dialogue).getByRole('button', { name: 'Refuser' }))
    await screen.findByText('Demande refusée.')
    expect(appels.find((a) => a.cle.endsWith('/decision'))?.corps).toEqual({ accorder: false, motifRefus: 'Budget épuisé' })
  })
})
