import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { AgentFormation, FormationPrevue, PlanFormation } from './planFormation.ts'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

function afficher() {
  render(
    <MemoryRouter initialEntries={['/rh/formations']}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

const agent = (id: number, nom: string, recent = false): AgentFormation => ({
  id, nom, matricule: `M-${id}`, poste: 'Comptable', direction: 'Comptabilité', recent, present: null,
})

const formation = (actions: Partial<FormationPrevue['actions']>, modifs: Partial<FormationPrevue> = {}): FormationPrevue => ({
  id: 3, directionId: 4, direction: 'Comptabilité', intitule: 'Excel avancé', objectif: 'Tenir les comptes',
  nature: 'PERFECTIONNEMENT', etranger: false, organisme: null, lieu: null, trimestre: 2, dateDebut: null, dateFin: null,
  nombre: 2, cout: 45000, etat: 'RETENUE', proposeePar: 'Paul Noël', proposeeLe: '2026-12-29T15:00:00Z', motif: null,
  participants: [agent(21, 'Marie Pierre', true)],
  actions: {
    modifier: false, supprimer: false, retenir: false, ecarter: false, organiser: false, realiser: false, annuler: false, ...actions,
  },
  version: 5, ...modifs,
})

const plan = (
  actions: Partial<PlanFormation['actions']>, formations: FormationPrevue[], modifs: Partial<PlanFormation> = {},
): PlanFormation => ({
  exercice: 2026, libelle: '2026-2027', debut: '2026-10-01', fin: '2027-09-30', etat: 'PREPARATION', soumisPar: null,
  soumisLe: null, reservePar: null, decidePar: null, decideLe: null, decideA: null, motifRenvoi: null, omrhLe: null,
  omrhReference: null, formations,
  actions: {
    proposer: false, soumettre: false, decider: false, reserver: false, leverReserve: false, reviser: false, transmettre: false, ...actions,
  },
  version: 8, ...modifs,
})

const routes = (permissions: string[], p: PlanFormation) => ({
  'GET /api/auth/session': () => ({ corps: session(['RH_FORMATION_CONSULTER', ...permissions]) }),
  'GET /api/rh/plans-formation': () => ({
    corps: [{ exercice: 2027, libelle: '2027-2028', courant: false }, { exercice: 2026, libelle: '2026-2027', courant: true }],
  }),
  'GET /api/rh/plans-formation/2026': () => ({ corps: p }),
  'GET /api/rh/formations-prevues/entites': () => ({
    corps: [{ id: 4, code: 'SC', libelle: 'Comptabilité', type: 'SERVICE', parentId: null }],
  }),
  'GET /api/rh/formations-prevues/agents': () => ({ corps: [agent(21, 'Marie Pierre', true), agent(22, 'Jean Louis')] }),
})

describe('Plan de formation', () => {
  it("affiche l'exercice en cours, et ne compte pas les propositions ni les formations annulées", async () => {
    serveurFactice(routes([], plan({}, [
      formation({}),
      formation({}, { id: 4, intitule: 'Archivage', etat: 'PROPOSEE', cout: 99000 }),
      formation({}, { id: 5, intitule: 'Anglais', etat: 'ANNULEE', motif: 'Organisme fermé' }),
    ])))
    afficher()
    expect(await screen.findByRole('heading', { name: /Plan 2026-2027/ })).toBeInTheDocument()
    expect(screen.getAllByText('Prévue de janvier à mars')).toHaveLength(2)
    expect(screen.getByText('Archivage')).toBeInTheDocument()
    expect(screen.queryByText('Anglais')).not.toBeInTheDocument()
    const total = screen.getByText(/Total du plan/).closest('tr')!
    expect(total).toHaveTextContent('1 formation')
    expect(total).toHaveTextContent('2 agents')
    expect(total).toHaveTextContent(/45\s000,00 HTG/)
    expect(screen.queryByRole('button', { name: 'Proposer une formation' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /Afficher les formations écartées/ }))
    expect(screen.getByText('Motif : Organisme fermé')).toBeInTheDocument()
  })

  it("propose une formation à partir d'un besoin noté dans une évaluation", async () => {
    const appels = serveurFactice({
      ...routes(['RH_FORMATION_PROPOSER'], plan({ proposer: true }, [])),
      'GET /api/rh/plans-formation/2026/besoins': () => ({
        corps: [{ agentId: 21, agent: 'Marie Pierre', directionId: 4, besoin: 'Tableaux croisés', origine: 'Évaluation 2025-2026' }],
      }),
      'POST /api/rh/plans-formation/2026/formations': () => ({ statut: 201, corps: { id: 9, etat: 'PROPOSEE' } }),
    })
    const u = userEvent.setup()
    afficher()
    await u.click(await screen.findByRole('button', { name: /Besoins notés/ }))
    await u.click(await screen.findByRole('button', { name: 'Proposer' }))
    const d = screen.getByRole('dialog')
    expect(within(d).getByLabelText(/Besoin du service/)).toHaveValue('Tableaux croisés')
    await u.type(within(d).getByLabelText(/Intitulé/), 'Excel avancé')
    await u.selectOptions(within(d).getByLabelText(/Nature/), 'PERFECTIONNEMENT')
    await u.selectOptions(within(d).getByLabelText(/Trimestre/), '2')
    expect(await within(d).findByText(/garantie après deux ans/)).toBeInTheDocument()
    await u.click(within(d).getByLabelText('Ajouter un agent'))
    await u.click(await within(d).findByRole('option', { name: /Jean Louis/ }))
    expect(within(d).getByLabelText(/Nombre d'agents/)).toHaveValue(2)
    await u.click(within(d).getByRole('button', { name: 'Proposer' }))
    expect(await screen.findByText(/Formation proposée/)).toBeInTheDocument()
    expect(appels.find((a) => a.cle.startsWith('POST'))?.corps).toMatchObject({
      directionId: 4, intitule: 'Excel avancé', objectif: 'Tableaux croisés', trimestre: 2, nombre: 2, cout: null,
      participants: [21, 22], dateDebut: null,
    })
  })

  it('laisse le DG renvoyer le plan avec un motif, sur la version affichée', async () => {
    const appels = serveurFactice({
      ...routes([], plan({ decider: true, reserver: true }, [formation({})], { etat: 'SOUMIS', soumisPar: 'Anne Jean', soumisLe: '2026-12-29T15:00:00Z' })),
      'POST /api/rh/plans-formation/2026/decision': () => ({ statut: 204 }),
    })
    const u = userEvent.setup()
    afficher()
    await u.click(await screen.findByRole('button', { name: 'Renvoyer à la RH' }))
    const d = screen.getByRole('dialog')
    await u.type(within(d).getByLabelText(/Motif/), 'Coût trop élevé')
    await u.click(within(d).getByRole('button', { name: 'Renvoyer' }))
    await screen.findByText('Plan renvoyé à la RH.')
    expect(appels.find((a) => a.cle.endsWith('/decision'))?.corps).toEqual({ approuver: false, motif: 'Coût trop élevé', version: 8 })
  })

  it('inscrit la formation au dossier des seuls présents', async () => {
    const f = formation({ realiser: true }, {
      etat: 'APPROUVEE', dateDebut: '2026-11-03', dateFin: '2026-11-05', participants: [agent(21, 'Marie Pierre'), agent(22, 'Jean Louis')],
    })
    const appels = serveurFactice({
      ...routes([], plan({}, [f], { etat: 'APPROUVE' })),
      'POST /api/rh/formations-prevues/3/realisation': () => ({ statut: 204 }),
    })
    const u = userEvent.setup()
    afficher()
    await u.click(await screen.findByRole('button', { name: 'Noter la réalisation' }))
    const d = screen.getByRole('dialog')
    await u.click(within(d).getByLabelText('Certificat obtenu par Marie Pierre'))
    await u.click(within(d).getByLabelText('Jean Louis'))
    await u.click(within(d).getByRole('button', { name: 'Inscrire aux dossiers' }))
    await waitFor(() => expect(appels.find((a) => a.cle.endsWith('/realisation'))?.corps).toMatchObject({
      dateDebut: '2026-11-03', dateFin: '2026-11-05', presents: [{ agentId: 21, certificat: true }],
    }))
    expect(await screen.findByText('Formation inscrite au dossier de 1 agent.')).toBeInTheDocument()
  })
})
