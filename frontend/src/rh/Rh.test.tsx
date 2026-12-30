import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import { DemandesDuDossier } from './DemandesModification.tsx'
import { moisCourant } from './outils.ts'
import type { DemandeDetail, FeuilleConge, LignePresence, Simulation, TypeConge } from './types.ts'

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

const types: TypeConge[] = [
  { id: 1, code: 'ANNUEL', libelle: 'Congé annuel', decompteSolde: true, joursParExercice: 15, justificatifRequis: false, actif: true, imputeSur: null, plafondJours: null, plafondParExercice: false },
  { id: 2, code: 'MALADIE', libelle: 'Congé de maladie', decompteSolde: false, joursParExercice: null, justificatifRequis: true, actif: true, imputeSur: null, plafondJours: 22, plafondParExercice: true },
]

/** Simulation d'essai : une semaine de congé, solde complet. */
const simulation: Simulation = {
  joursOuvrables: 5,
  dateReprise: '2027-01-18',
  exercice: 2026,
  libelleExercice: '2026-2027',
  solde: { typeId: 1, type: 'Congé annuel', exercice: 2026, libelleExercice: '2026-2027', acquis: 15, report: 0, pris: 0, enAttente: 0, restant: 15, anneesService: 2, ouverture: '2026-10-01' },
}

/** Demande d'essai au contrôle de la DRH, avec les actions voulues. */
const demande = (
  actions: Omit<DemandeDetail['actions'], 'modifier' | 'corriger'> & { modifier?: boolean; corriger?: boolean },
  joursOuvrables = 5,
): DemandeDetail => ({
  demande: {
    id: 31,
    agentId: 5,
    agent: 'Marie Pierre',
    matricule: 'M-001',
    poste: 'Comptable',
    direction: 'Service de la comptabilité',
    typeId: 1,
    type: 'Congé annuel',
    dateDebut: '2027-01-11',
    dateFin: '2027-01-15',
    dateReprise: '2027-01-18',
    joursOuvrables,
    exercice: '2026-2027',
    statut: 'EN_COURS',
    etapeEnAttente: 'Contrôle de la DRH',
    pourLeCompte: false,
    soumiseLe: '2026-12-10T14:00:00Z',
  },
  motif: null,
  derogation: null,
  pieceJointeId: null,
  saisiePar: 'Marie Pierre',
  historique: [{ etapeCode: null, etape: null, nature: 'SOUMISSION', avis: null, auteur: 'Marie Pierre', date: '2026-12-10T14:00:00Z', commentaire: null }],
  solde: { ...simulation.solde!, restant: 3, enAttente: joursOuvrables },
  actions: { modifier: false, corriger: false, ...actions },
})

afterEach(() => vi.unstubAllGlobals())

describe('Module RH', () => {
  it('laisse la DRH corriger une demande avec la raison', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_CONTROLER']) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: null, annuler: false, corriger: true }) }),
      'GET /api/rh/conges/types': () => ({ corps: types }),
      'POST /api/rh/conges/simulation?demande=31': () => ({ corps: simulation }),
      'PUT /api/rh/conges/31/correction': () => ({ corps: demande({ traiter: null, annuler: false, corriger: true }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Corriger (DRH)' }))
    await u.type(screen.getByLabelText('Erreur corrigée (obligatoire)'), "L'agent s'est trompé de semaine")
    await screen.findByRole('option', { name: 'Congé annuel' })
    await u.click(screen.getByRole('button', { name: 'Enregistrer la correction' }))
    await waitFor(() => expect(appels.some((a) => a.cle === 'PUT /api/rh/conges/31/correction')).toBe(true))
    expect(appels.find((a) => a.cle === 'PUT /api/rh/conges/31/correction')!.corps).toMatchObject({
      raison: "L'agent s'est trompé de semaine",
      dateDebut: '2027-01-11',
    })
  })

  it('laisse le demandeur modifier sa demande tant qu’aucun supérieur n’a réagi', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: null, annuler: false, modifier: true }) }),
      'GET /api/rh/conges/types': () => ({ corps: types }),
      'POST /api/rh/conges/simulation?demande=31': () => ({ corps: simulation }),
      'PUT /api/rh/conges/31': () => ({ corps: demande({ traiter: null, annuler: false, modifier: true }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Modifier' }))
    expect(screen.getByRole('button', { name: 'Supprimer' })).toBeInTheDocument()
    expect(screen.getByText("Demande d'autorisation de congé")).toBeInTheDocument()
    const du = await screen.findByLabelText('Du')
    expect(du).toHaveValue('2027-01-11')
    await u.clear(screen.getByLabelText('Au (inclus)'))
    await u.type(screen.getByLabelText('Au (inclus)'), '2027-01-14')
    await u.click(screen.getByRole('button', { name: 'Enregistrer les changements' }))
    await waitFor(() => expect(appels.some((a) => a.cle === 'PUT /api/rh/conges/31')).toBe(true))
    const put = appels.find((a) => a.cle === 'PUT /api/rh/conges/31')!
    expect(put.corps).toMatchObject({ typeId: 1, dateDebut: '2027-01-11', dateFin: '2027-01-14' })
  })

  it('imprime la feuille de congé avec les avis rendus et les articles du décret', async () => {
    const d = demande({ traiter: null, annuler: false })
    // Contractuel : 15 jours, ce congé de 5 jours en cours n'est pas encore déduit du solde.
    d.solde = { ...d.solde!, restant: 15, enAttente: 5 }
    d.demande.chevauchement = { exerciceDebut: '2026-2027', joursExerciceDebut: 3, exerciceSuivant: '2027-2028', joursExerciceSuivant: 2 }
    d.historique.push({
      etapeCode: 'AVIS_SUPERIEUR',
      etape: 'Avis du chef de service (supérieur hiérarchique immédiat)',
      nature: 'AVIS',
      avis: 'FAVORABLE',
      auteur: 'Chef Comptable',
      date: '2026-12-11T14:00:00Z',
      commentaire: null,
    })
    d.historique.push({
      etapeCode: 'AVIS_DIRECTEUR',
      etape: 'Avis du directeur',
      nature: 'AVIS',
      avis: 'FAVORABLE',
      auteur: 'Jean Directeur',
      date: '2026-12-12T14:00:00Z',
      commentaire: null,
      signataire: 'Jean Directeur, Directeur administratif',
      codeVerification: '7K4Q-92XD',
    })
    const feuille: FeuilleConge = {
      detail: d,
      codeType: 'ANNUEL',
      statutEmploi: 'CONTRACTUEL',
      dateEntree: '2013-01-02',
      carriere: [
        { statutEmploi: 'CONTRACTUEL', debut: '2013-01-02', fin: '2015-09-30' },
        { statutEmploi: 'FONCTIONNAIRE', debut: '2015-10-01', fin: null },
      ],
      anciennete: { annees: 13, mois: 11 },
      etapes: [
        { id: 1, ordre: 10, code: 'AVIS_SUPERIEUR', libelle: 'Avis du chef de service (supérieur hiérarchique immédiat)', nature: 'AVIS', actif: true },
        { id: 2, ordre: 20, code: 'AVIS_DIRECTEUR', libelle: 'Avis du directeur', nature: 'AVIS', actif: true },
        { id: 4, ordre: 40, code: 'CONTROLE_DRH', libelle: 'Contrôle et approbation de la DRH', nature: 'CONTROLE', actif: true },
        { id: 5, ordre: 50, code: 'DECISION_DG', libelle: 'Décision de la Direction générale', nature: 'DECISION', actif: true },
      ],
    }
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/conges/31/feuille': () => ({ corps: feuille }),
    })
    afficher('/rh/conges/31/feuille')
    expect(await screen.findByRole('heading', { name: /Demande d'autorisation de congé annuel/ })).toBeInTheDocument()
    expect(screen.getByText(/Contractuel de 02\/01\/2013 à 30\/09\/2015/)).toBeInTheDocument()
    expect(screen.getByText(/Rendu dans SIGA par Chef Comptable/)).toBeInTheDocument()
    expect(screen.getByText('Avis du directeur')).toBeInTheDocument()
    expect(screen.getByText('Jean Directeur, Directeur administratif')).toBeInTheDocument()
    expect(screen.getByText('7K4Q-92XD')).toBeInTheDocument()
    expect(screen.getAllByText(/Nombre de jours restants :/)[0].querySelector('strong')).toHaveTextContent('10')
    expect(screen.getByText('10 (exercice 2026-2027)')).toBeInTheDocument()
    expect(screen.queryByText(/signature manuscrite/)).not.toBeInTheDocument()
    expect(
      screen.getByText(
        "Ce congé chevauche deux exercices : 3 jours déduits de l'exercice 2026-2027 et 2 jours de l'exercice 2027-2028.",
      ),
    ).toBeInTheDocument()
    expect(screen.queryByText(/directeur général adjoint/)).not.toBeInTheDocument()
    expect(screen.getByText('Article 110')).toBeInTheDocument()
    expect(screen.getByText('Article 13')).toBeInTheDocument()
    expect(screen.getByText(/même échelle de congé annuel/)).toBeInTheDocument()
  })
  it("ouvre à tout agent son dossier et ses congés, et le reste selon ses droits", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: session([]) }) })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Mon dossier' })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Congés' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Personnel' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Présences' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Paramètres des congés' })).not.toBeInTheDocument()
  })

  it('montre au gestionnaire RH le personnel, les présences et les paramètres', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({
        corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER', 'RH_PRESENCE_SAISIR', 'RH_CONGE_PARAMETRER']),
      }),
    })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: 'Personnel' })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Présences' })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Paramètres des congés' })).toBeInTheDocument()
  })

  it("prévient l'agent dont le compte n'est relié à aucun dossier", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/mon-dossier': () => ({ statut: 204 }),
    })
    afficher('/rh/mon-dossier')
    expect(await screen.findByText(/relié à aucun dossier du personnel/)).toBeInTheDocument()
  })

  it('simule puis soumet une demande de congé pour soi', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/conges?vue=MES_DEMANDES': () => ({ corps: [] }),
      'GET /api/rh/conges/types': () => ({ corps: types }),
      'POST /api/rh/conges/simulation': () => ({ corps: simulation }),
      'POST /api/rh/conges': () => ({ statut: 201, corps: demande({ traiter: null, annuler: true }) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: null, annuler: true }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges')
    await u.click(await screen.findByRole('button', { name: 'Nouvelle demande' }))
    expect(screen.queryByLabelText('Pour')).not.toBeInTheDocument()
    await screen.findByRole('option', { name: 'Congé annuel' })
    await u.type(screen.getByLabelText('Du'), '2027-01-11')
    await u.type(screen.getByLabelText('Au (inclus)'), '2027-01-15')
    expect(await screen.findByText('18/01/2027')).toBeInTheDocument()
    expect(screen.getByText('15 jours')).toBeInTheDocument()
    await u.type(screen.getByLabelText(/Signature électronique/), 'MotDePasse-2026')
    await u.click(screen.getByRole('button', { name: 'Signer et soumettre' }))
    expect(await screen.findByRole('heading', { name: /Congé annuel de Marie Pierre/ })).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges')?.corps).toEqual({
      agentId: null,
      typeId: 1,
      dateDebut: '2027-01-11',
      dateFin: '2027-01-15',
      motif: null,
      pieceJointeId: null,
      signature: 'MotDePasse-2026',
    })
  })

  it("joint le formulaire signé quand le chef saisit pour un agent sans compte", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_AVIS_SERVICE']) }),
      'GET /api/rh/conges?vue=MES_DEMANDES': () => ({ corps: [] }),
      'GET /api/rh/conges/types': () => ({ corps: types }),
      'GET /api/rh/conges/agents-sans-compte': () => ({ corps: [{ id: 5, matricule: 'M-001', nomComplet: 'Marie Pierre' }] }),
      'POST /api/rh/conges/simulation': () => ({ corps: simulation }),
      'POST /api/rh/conges/justificatifs?agentId=5': () => ({ statut: 201, corps: { id: 77 } }),
      'POST /api/rh/conges': () => ({ statut: 201, corps: demande({ traiter: 'AVIS', annuler: true }) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: 'AVIS', annuler: true }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges')
    await u.click(await screen.findByRole('button', { name: 'Nouvelle demande' }))
    await screen.findByRole('option', { name: /Marie Pierre/ })
    await u.selectOptions(screen.getByLabelText('Pour'), '5')
    expect(screen.getByText(/joignez son formulaire de demande signé/)).toBeInTheDocument()
    await u.type(screen.getByLabelText('Du'), '2027-01-11')
    await u.type(screen.getByLabelText('Au (inclus)'), '2027-01-15')
    await u.type(screen.getByLabelText(/Signature électronique/), 'MotDePasse-2026')
    await u.click(screen.getByRole('button', { name: 'Signer et soumettre' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Joignez le formulaire de demande signé')
    await u.upload(screen.getByLabelText('Formulaire signé'), new File(['%PDF'], 'formulaire.pdf', { type: 'application/pdf' }))
    await u.click(screen.getByRole('button', { name: 'Signer et soumettre' }))
    await screen.findByRole('heading', { name: /Congé annuel de Marie Pierre/ })
    const envoi = appels.find((a) => a.cle === 'POST /api/rh/conges')?.corps as Record<string, unknown>
    expect(envoi.agentId).toBe(5)
    expect(envoi.pieceJointeId).toBe(77)
  })

  it('demande une dérogation à la DRH quand la demande dépasse le solde', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_CONTROLER']) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: 'CONTROLE', annuler: false }) }),
      'POST /api/rh/conges/31/traitement': () => ({ corps: demande({ traiter: null, annuler: false }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Contrôle de la DRH' }))
    const derogation = screen.getByLabelText(/Dérogation au solde \(obligatoire/)
    expect(derogation).toBeRequired()
    await u.type(derogation, 'Reliquat de 2025 validé par la DG')
    await u.type(screen.getByLabelText(/Signature électronique/), '123456')
    await u.click(screen.getByRole('button', { name: 'Signer et enregistrer' }))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/31/traitement')?.corps).toEqual({
      avis: 'FAVORABLE',
      commentaire: null,
      derogation: 'Reliquat de 2025 validé par la DG',
      signature: '123456',
    })
  })

  it('demande la dérogation au DG pour un directeur, sans contrôle de la DRH', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_DECIDER']) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: 'DECISION', annuler: false }) }),
      'POST /api/rh/conges/31/traitement': () => ({ corps: demande({ traiter: null, annuler: false }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Décision de la Direction générale' }))
    const derogation = screen.getByLabelText(/Dérogation au solde \(obligatoire/)
    await u.type(derogation, 'Mission urgente')
    await u.type(screen.getByLabelText(/Signature électronique/), '123456')
    await u.click(screen.getByRole('button', { name: 'Signer et enregistrer' }))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/31/traitement')?.corps).toMatchObject({
      avis: 'FAVORABLE',
      derogation: 'Mission urgente',
    })
  })

  it('laisse le DG se réserver la demande puis revenir sur la décision du DGA', async () => {
    const refusee: DemandeDetail = {
      ...demande({ traiter: null, annuler: false, reviser: true }),
      decisionTitre: 'DGA',
    }
    refusee.demande = { ...refusee.demande, statut: 'REFUSEE', etapeEnAttente: null }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_DECIDER']) }),
      'GET /api/rh/conges/31': () => ({ corps: demande({ traiter: 'DECISION', annuler: false, reserver: true }) }),
      'POST /api/rh/conges/31/reservation': () => ({ corps: refusee }),
      'POST /api/rh/conges/31/revision': () => ({ corps: demande({ traiter: null, annuler: false }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Me la réserver' }))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/31/reservation')?.corps).toEqual({ reserver: true })
    expect(await screen.findByText('Signée par le DGA, par délégation')).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Revenir sur la décision du DGA' }))
    await u.type(screen.getByLabelText(/Motif/), 'Congé déjà promis')
    // Le congé refusé redevient accordé : au-delà du solde, la dérogation est motivée.
    await u.type(screen.getByLabelText(/Dérogation au solde \(obligatoire/), 'Mission urgente')
    await u.type(screen.getByLabelText(/Signature électronique/), '123456')
    await u.click(screen.getByRole('button', { name: 'Signer et enregistrer' }))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/31/revision')?.corps).toMatchObject({
      motif: 'Congé déjà promis',
      derogation: 'Mission urgente',
      signature: '123456',
    })
  })

  it('laisse la Direction générale rétablir le congé annulé d’un directeur', async () => {
    const annulee = demande({ traiter: null, annuler: false, retablir: true })
    annulee.demande = { ...annulee.demande, statut: 'ANNULEE', etapeEnAttente: null }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_DECIDER']) }),
      'GET /api/rh/conges/31': () => ({ corps: annulee }),
      'POST /api/rh/conges/31/retablissement': () => ({ corps: demande({ traiter: null, annuler: false }) }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/31')
    await u.click(await screen.findByRole('button', { name: 'Rétablir le congé' }))
    await u.type(screen.getByLabelText(/Motif/), 'Annulation à tort')
    await u.type(screen.getByLabelText(/Dérogation au solde \(obligatoire/), 'Reliquat')
    await u.type(screen.getByLabelText(/Signature électronique/), '123456')
    await u.click(screen.getByRole('button', { name: 'Signer et enregistrer' }))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/31/retablissement')?.corps).toMatchObject({
      motif: 'Annulation à tort',
    })
  })

  it('enregistre la feuille de présence du jour', async () => {
    const lignes: LignePresence[] = [
      { agentId: 5, matricule: 'M-001', nom: 'Pierre', prenom: 'Marie', directionId: 4, presence: null, conge: null },
      { agentId: 6, matricule: 'M-002', nom: 'Joseph', prenom: 'Paul', directionId: 4, presence: null, conge: 'Congé annuel' },
    ]
    const routes: Parameters<typeof serveurFactice>[0] = {
      'GET /api/auth/session': () => ({ corps: session(['RH_PRESENCE_SAISIR']) }),
      'GET /api/rh/entites': () => ({ corps: [] }),
      'PUT /api/rh/presences': () => ({ corps: { enregistrees: 1 } }),
    }
    const appels = serveurFactice(
      new Proxy(routes, {
        get: (cible, cle: string) => cible[cle] ?? (cle.startsWith('GET /api/rh/presences?date=') ? () => ({ corps: lignes }) : undefined),
      }),
    )
    const u = userEvent.setup()
    afficher('/rh/presences')
    expect(await screen.findByText('En congé (Congé annuel)')).toBeInTheDocument()
    await u.selectOptions(screen.getByLabelText('Situation de Pierre Marie'), 'RETARD')
    await u.type(screen.getByLabelText('Arrivée de Pierre Marie'), '08:40')
    // La recherche cache des lignes sans perdre ce qui y est déjà saisi.
    await u.type(screen.getByLabelText('Rechercher un agent'), 'joseph')
    expect(screen.queryByLabelText('Situation de Pierre Marie')).not.toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: /Enregistrer la feuille/ }))
    expect(await screen.findByText('1 ligne enregistrée.')).toBeInTheDocument()
    const envoi = appels.find((a) => a.cle === 'PUT /api/rh/presences')?.corps as { lignes: unknown[] }
    expect(envoi.lignes).toEqual([{ agentId: 5, statut: 'RETARD', heureArrivee: '08:40', heureDepart: null, motif: null }])
  })

  it("demande au consultant le congé prévu à son contrat et enregistre le niveau d'étude", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER']) }),
      'GET /api/rh/agents?page=0': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/entites': () => ({ corps: [{ id: 4, code: 'CPT', libelle: 'Comptabilité', type: 'SERVICE', parentId: null }] }),
      'POST /api/rh/agents': () => ({ statut: 400, corps: { detail: 'Arrêt du test.' } }),
    })
    const u = userEvent.setup()
    afficher('/rh/personnel')
    await u.click(await screen.findByRole('button', { name: 'Nouveau dossier' }))
    const fenetre = within(screen.getByRole('dialog'))
    expect(fenetre.queryByLabelText(/Congé annuel prévu au contrat/)).not.toBeInTheDocument()
    await u.selectOptions(screen.getByLabelText("Statut d'emploi"), 'CONSULTANT')
    await u.type(screen.getByLabelText(/Congé annuel prévu au contrat/), '12')
    await u.click(screen.getByLabelText(/garder son matricule actuel/))
    expect(screen.getByLabelText('Matricule')).toBeEnabled()
    await u.type(screen.getByLabelText('Matricule'), 'C-001')
    await u.type(screen.getByLabelText('Nom'), 'Jean')
    await u.type(screen.getByLabelText('Prénom'), 'Luc')
    await fenetre.findByRole('option', { name: 'Comptabilité' })
    await u.selectOptions(fenetre.getByLabelText('Affectation'), '4')
    await u.type(screen.getByLabelText("Date d'entrée à l'ARCA"), '2026-01-05')
    await u.selectOptions(screen.getByLabelText("Niveau d'étude"), 'MASTER')
    await u.click(screen.getByRole('button', { name: 'Enregistrer' }))
    await screen.findByText('Arrêt du test.')
    const envoi = appels.find((a) => a.cle === 'POST /api/rh/agents')?.corps as Record<string, unknown>
    expect(envoi).toMatchObject({ matricule: 'C-001', statutEmploi: 'CONSULTANT', congeAnnuelContrat: 12, niveauEtude: 'MASTER', diplome: null })
  })
  it('choisit le lieu de naissance par département, arrondissement et commune, avec état civil et banque', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER']) }),
      'GET /api/rh/agents?page=0': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/entites': () => ({ corps: [{ id: 4, code: 'CPT', libelle: 'Comptabilité', type: 'SERVICE', parentId: null }] }),
      'GET /api/rh/referentiels': () => ({
        corps: {
          communes: [
            { id: 1, departement: 'OUEST', departementLibelle: 'Ouest', arrondissement: 'Port-au-Prince', libelle: 'Pétion-Ville' },
            { id: 2, departement: 'OUEST', departementLibelle: 'Ouest', arrondissement: 'Léogâne', libelle: 'Léogâne' },
            { id: 3, departement: 'NORD', departementLibelle: 'Nord', arrondissement: 'Cap-Haïtien', libelle: 'Cap-Haïtien' },
          ],
          banques: [{ code: 'UNIBANK', libelle: 'Unibank' }],
        },
      }),
      'POST /api/rh/agents': () => ({ statut: 400, corps: { detail: 'Arrêt du test.' } }),
    })
    const u = userEvent.setup()
    afficher('/rh/personnel')
    await u.click(await screen.findByRole('button', { name: 'Nouveau dossier' }))
    const fenetre = within(screen.getByRole('dialog'))
    await fenetre.findByRole('option', { name: 'Ouest' })
    await u.selectOptions(fenetre.getByLabelText('Département de naissance'), 'OUEST')
    expect(fenetre.queryByRole('option', { name: 'Cap-Haïtien' })).not.toBeInTheDocument()
    await u.selectOptions(fenetre.getByLabelText('Arrondissement de naissance'), 'Port-au-Prince')
    await u.selectOptions(fenetre.getByLabelText('Commune de naissance'), '1')
    await u.selectOptions(fenetre.getByLabelText('État civil'), 'MARIE')
    await u.type(fenetre.getByLabelText(/NINU/), '0123456789')
    expect(fenetre.queryByLabelText('Numéro de compte bancaire')).not.toBeInTheDocument()
    await u.selectOptions(fenetre.getByLabelText('Banque'), 'UNIBANK')
    await u.type(fenetre.getByLabelText('Numéro de compte bancaire'), '1234-5678')
    await u.type(fenetre.getByLabelText('Nom'), 'Jean')
    await u.type(fenetre.getByLabelText('Prénom'), 'Luc')
    await fenetre.findByRole('option', { name: 'Comptabilité' })
    await u.selectOptions(fenetre.getByLabelText('Affectation'), '4')
    await u.type(fenetre.getByLabelText("Date d'entrée à l'ARCA"), '2026-01-05')
    await u.click(fenetre.getByRole('button', { name: 'Enregistrer' }))
    await screen.findByText('Arrêt du test.')
    const envoi = appels.find((a) => a.cle === 'POST /api/rh/agents')?.corps as Record<string, unknown>
    expect(envoi).toMatchObject({
      communeNaissanceId: 1,
      lieuNaissance: null,
      etatCivil: 'MARIE',
      ninu: '0123456789',
      banqueCode: 'UNIBANK',
      numeroCompte: '1234-5678',
    })
  })
  it("affiche le tableau de bord RH sur la page d'accueil : chiffres clés et dossiers à compléter", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE']) }),
      'GET /api/rh/tableau-de-bord': () => ({
        corps: {
          date: '2026-12-11',
          effectif: 12,
          departsEnCours: 1,
          parStatutEmploi: [{ cle: 'FONCTIONNAIRE', libelle: null, nombre: 12 }],
          parSexe: [{ cle: 'F', libelle: 'Femmes', nombre: 7 }],
          parEntite: [{ cle: '4', libelle: 'Comptabilité', nombre: 12 }],
          presencesSaisies: 9,
          enCongeAujourdhui: { total: 1, lignes: [{ agentId: 5, nom: 'Marie Pierre', detail: 'Congé annuel, reprise le 15/12/2026' }] },
          congesAVenir: { total: 0, lignes: [] },
          demandesEnCours: 3,
          departs: { total: 1, lignes: [{ agentId: 6, nom: 'Paul Joseph', detail: 'départ le 31/12/2026' }] },
          dossiersACompleter: { total: 1, lignes: [{ agentId: 7, nom: 'Luc Jean', detail: 'manque : photo, NINU' }] },
          anniversaires: { total: 0, lignes: [] },
          echeances: { total: 1, lignes: [{ agentId: 9, nom: 'Rose Michel', detail: 'Fin de contrat le 31/01/2027' }] },
        },
      }),
    })
    afficher('/')
    expect(await screen.findByText('agents en activité')).toBeInTheDocument()
    expect(screen.getByText('présences du jour non saisies').previousSibling).toHaveTextContent('2')
    expect(screen.getByRole('link', { name: 'Luc Jean' })).toHaveAttribute('href', '/rh/personnel/7')
    expect(screen.getByText('– manque : photo, NINU')).toBeInTheDocument()
    expect(screen.getByText('Échéances à suivre')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Rose Michel' })).toHaveAttribute('href', '/rh/personnel/9')
    expect(screen.getByText('Fonctionnaire')).toBeInTheDocument()
  })
  it('montre le calendrier des absences à ceux qui traitent les congés', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_AVIS_SERVICE']) }),
      'GET /api/rh/entites': () => ({ corps: [] }),
      [`GET /api/rh/conges/calendrier?mois=${moisCourant()}`]: () => ({
        corps: {
          du: '2027-01-01',
          au: '2027-01-31',
          effectif: 6,
          joursNonOuvrables: ['2027-01-01', '2027-01-02', '2027-01-03'],
          absences: [
            { demandeId: 3, agentId: 5, agent: 'Marie Pierre', directionId: 4, type: 'Congé annuel', du: '2027-01-11', au: '2027-01-15', accordee: true },
            { demandeId: 4, agentId: 6, agent: 'Paul Joseph', directionId: 4, type: 'Congé annuel', du: '2027-01-14', au: '2027-01-20', accordee: false },
          ],
        },
      }),
    })
    afficher('/rh/conges?vue=CALENDRIER')
    expect(await screen.findByRole('link', { name: /du 14\/01\/2027 au 20\/01\/2027 \(en cours\)/ })).toHaveAttribute('href', '/rh/conges/4')
    const total = screen.getByRole('row', { name: /Absents sur 6/ })
    expect(within(total).getAllByText('1')).toHaveLength(5)
    expect(screen.queryByText('Aucune demande.')).not.toBeInTheDocument()
  })
  it('modifie une ligne des droits et un jour férié depuis les paramètres', async () => {
    const annee = new Date().getFullYear()
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_PARAMETRER']) }),
      'GET /api/rh/conges/types': () => ({
        corps: [{ id: 1, code: 'ANNUEL', libelle: 'Congé annuel', decompteSolde: true, joursParExercice: 15, justificatifRequis: false, actif: true, plafondJours: null, plafondParExercice: false, imputeSur: null }],
      }),
      [`GET /api/rh/conges/jours-feries?annee=${annee}`]: () => ({ corps: [{ id: 8, date: `${annee}-05-01`, libelle: 'Fête du Travail' }] }),
      'GET /api/rh/conges/circuit': () => ({ corps: [] }),
      'GET /api/rh/conges/droits': () => ({ corps: [{ id: 3, typeId: 1, statutEmploi: 'FONCTIONNAIRE', anneesMin: 5, jours: 20 }] }),
      'PUT /api/rh/conges/droits/3': () => ({ corps: {} }),
      'PUT /api/rh/conges/jours-feries/8': () => ({ corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/parametres')
    await u.click(await screen.findByRole('button', { name: 'Modifier la ligne Fonctionnaire à partir de 5 ans' }))
    const jours = screen.getByLabelText('Jours')
    expect(jours).toHaveValue(20)
    await u.clear(jours)
    await u.type(jours, '22')
    await u.click(screen.getAllByRole('button', { name: 'Enregistrer la modification' })[0])
    await waitFor(() => expect(appels.find((a) => a.cle === 'PUT /api/rh/conges/droits/3')?.corps).toMatchObject({ anneesMin: 5, jours: 22 }))

    await u.click(screen.getByRole('button', { name: 'Modifier Fête du Travail' }))
    const fete = screen.getByLabelText('Fête')
    await u.clear(fete)
    await u.type(fete, 'Fête de l’Agriculture et du Travail')
    await u.click(screen.getByRole('button', { name: 'Enregistrer la modification' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'PUT /api/rh/conges/jours-feries/8')?.corps).toEqual({
        date: `${annee}-05-01`,
        libelle: 'Fête de l’Agriculture et du Travail',
      }),
    )
  })

  it('reprend en une fois les soldes des agents en poste avant SIGA', async () => {
    const ex = new Date().getMonth() >= 9 ? new Date().getFullYear() : new Date().getFullYear() - 1
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_MODIFIER']) }),
      [`GET /api/rh/soldes/reprise?exercice=${ex}`]: () => ({
        corps: [
          {
            agentId: 5, matricule: 'PIEM-00012', nomComplet: 'Marie Pierre', statutEmploi: 'FONCTIONNAIRE', dateEntree: '2015-10-01', saisi: false,
            solde: { ...simulation.solde!, acquis: 20, report: 20, pris: 0, restant: 40, prisHorsSiga: 0 },
          },
        ],
      }),
      'PUT /api/rh/soldes/reprise': () => ({ corps: [] }),
    })
    const u = userEvent.setup()
    afficher('/rh/soldes/reprise')
    const report = await screen.findByLabelText('Report de Marie Pierre')
    await u.clear(report)
    await u.type(report, '0')
    const horsSiga = screen.getByLabelText('Pris hors SIGA de Marie Pierre')
    await u.clear(horsSiga)
    await u.type(horsSiga, '3')
    expect(screen.getByText('17')).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: /Enregistrer \(1\)/ }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'PUT /api/rh/soldes/reprise')?.corps).toEqual({
        exercice: ex,
        lignes: [{ agentId: 5, joursAcquis: 20, joursReport: 0, joursPrisHorsSiga: 3 }],
      }),
    )
  })

  it('crée un nouveau type de congé depuis les paramètres', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_CONGE_PARAMETRER']) }),
      'GET /api/rh/conges/types': () => ({ corps: [] }),
      [`GET /api/rh/conges/jours-feries?annee=${new Date().getFullYear()}`]: () => ({ corps: [] }),
      'GET /api/rh/conges/circuit': () => ({ corps: [] }),
      'GET /api/rh/conges/droits': () => ({ corps: [] }),
      'POST /api/rh/conges/types': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges/parametres')
    await u.click(await screen.findByRole('button', { name: 'Nouveau type de congé' }))
    const fenetre = within(screen.getByRole('dialog'))
    await u.type(fenetre.getByLabelText('Libellé'), 'Congé de deuil')
    await u.type(fenetre.getByLabelText(/Plafond en jours/), '3')
    await u.click(fenetre.getByLabelText('Justificatif requis'))
    await u.click(fenetre.getByRole('button', { name: 'Enregistrer' }))
    await waitFor(() => expect(appels.some((a) => a.cle === 'POST /api/rh/conges/types')).toBe(true))
    expect(appels.find((a) => a.cle === 'POST /api/rh/conges/types')?.corps).toMatchObject({
      libelle: 'Congé de deuil',
      plafondJours: 3,
      justificatifRequis: true,
      actif: true,
    })
  })
  it('la DRH donne son accord à un prêt interne, qui passe au DG', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_PRET_VISER']) }),
      'GET /api/rh/demandes-pret': () => ({
        corps: [
          { id: 3, agent: 'Marie PIERRE', matricule: 'PIEM-00001', poste: 'Comptable', etat: 'DEMANDE', montant: 60000,
            mensualite: 5000, demandeLe: '2026-12-22T15:00:00Z', viseLe: null, retenue: { salaire: 40000, retenue: 0, net: 40000 },
            reserveePar: null, actions: { decider: true, reserver: false, leverReserve: false }, decideLe: null, decidePar: null },
        ],
      }),
      'POST /api/rh/demandes-pret/3/decision': () => ({ statut: 204 }),
    })
    const u = userEvent.setup()
    afficher('/rh/demandes-pret')
    const carte = within(await screen.findByRole('article', { name: 'Prêt demandé par Marie PIERRE' }))
    expect(carte.getByText(/pendant 12 mois/)).toBeInTheDocument()
    expect(carte.getByText(/après cette retenue/)).toHaveTextContent(/35\s000,00/)
    await u.click(carte.getByRole('button', { name: 'Accorder' }))
    await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Accorder le prêt' }))
    expect(await screen.findByText(/la demande passe à la Direction générale/)).toBeInTheDocument()
    expect(appels.find((a) => a.cle.startsWith('POST'))!.corps).toEqual({ accorder: true, motifRefus: null })
  })

  it('le DG se réserve un prêt et revient sur une décision du DGA', async () => {
    const pret = { agent: 'Marie PIERRE', matricule: 'PIEM-00001', poste: null, montant: 60000, mensualite: 5000,
      demandeLe: '2026-12-22T15:00:00Z', viseLe: '2026-12-22T15:10:00Z', retenue: null, reserveePar: null }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_PRET_DECIDER']) }),
      'GET /api/rh/demandes-pret': () => ({
        corps: [{ ...pret, id: 3, etat: 'VISE', actions: { decider: true, reserver: true, leverReserve: false }, decideLe: null, decidePar: null }],
      }),
      'GET /api/rh/demandes-pret/revisables': () => ({
        corps: [{ ...pret, id: 2, agent: 'Jean PAUL', etat: 'ACCORDE', actions: { decider: false, reserver: false, leverReserve: false },
          decideLe: '2026-12-22T15:20:00Z', decidePar: 'La DGA' }],
      }),
      'POST /api/rh/demandes-pret/3/reserve': () => ({ statut: 204 }),
      'POST /api/rh/demandes-pret/2/revision': () => ({ statut: 204 }),
    })
    const u = userEvent.setup()
    afficher('/rh/demandes-pret')
    await u.click(await screen.findByRole('button', { name: 'Me réserver la demande' }))
    expect(await screen.findByText(/Demande réservée/)).toBeInTheDocument()
    await u.click(await screen.findByRole('button', { name: 'Refuser finalement' }))
    const f = within(screen.getByRole('dialog'))
    await u.type(f.getByLabelText(/^Motif/), 'Budget épuisé')
    await u.click(f.getByRole('button', { name: 'Refuser le prêt' }))
    expect(await screen.findByText(/Décision revue pour Jean PAUL/)).toBeInTheDocument()
    expect(appels.filter((a) => a.cle.startsWith('POST')).map((a) => a.corps)).toEqual([{ reserver: true }, { motif: 'Budget épuisé' }])
  })
  it('le DRH tranche une demande de modification : refus motivé', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_MODIFICATION_VALIDER']) }),
      'GET /api/rh/demandes-modification': () => ({
        corps: [
          {
            id: 12, agentId: 5, agent: 'Marie Pierre', matricule: 'M-001', nature: 'DOSSIER', motif: 'Nouveau numéro',
            statut: 'EN_ATTENTE', demandeePar: 'Gestionnaire RH', demandeeLe: '2026-12-11T14:00:00Z',
            decideePar: null, decideeLe: null, motifRefus: null,
            changements: [{ champ: 'telephone', actuel: '3700-0000', demande: '3711-1111' }],
          },
        ],
      }),
      'POST /api/rh/demandes-modification/12/decision': () => ({ corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/rh/modifications')
    expect(await screen.findByText('Téléphone')).toBeInTheDocument()
    expect(screen.getByText('3711-1111')).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Refuser' }))
    const fenetre = within(screen.getByRole('dialog'))
    await u.type(fenetre.getByLabelText('Motif du refus'), 'Pièce manquante')
    await u.click(fenetre.getByRole('button', { name: 'Refuser la demande' }))
    await waitFor(() => expect(appels.some((a) => a.cle === 'POST /api/rh/demandes-modification/12/decision')).toBe(true))
    expect(appels.find((a) => a.cle === 'POST /api/rh/demandes-modification/12/decision')?.corps).toEqual({
      accepter: false,
      motifRefus: 'Pièce manquante',
      champs: null,
    })
  })
  it('propose au validateur, sur la fiche du dossier, de trancher la demande en attente', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_MODIFICATION_VALIDER']) }),
      'GET /api/rh/agents/5/demandes-modification?v=0': () => ({
        corps: [
          {
            id: 12, agentId: 5, agent: 'Marie Pierre', matricule: 'M-001', nature: 'DOSSIER', motif: null,
            statut: 'EN_ATTENTE', demandeePar: 'Gestionnaire RH', demandeeLe: '2026-12-11T14:00:00Z',
            decideePar: null, decideeLe: null, motifRefus: null,
            changements: [{ champ: 'poste', actuel: 'Comptable', demande: 'Chef comptable' }],
          },
        ],
      }),
    })
    render(
      <MemoryRouter>
        <FournisseurAuth>
          <DemandesDuDossier agentId={5} version={0} />
        </FournisseurAuth>
      </MemoryRouter>,
    )
    const lien = await screen.findByRole('link', { name: 'Accepter ou refuser' })
    expect(lien).toHaveAttribute('href', '/rh/modifications#demande-12')
    expect(screen.getByText('Chef comptable')).toBeInTheDocument()
  })
  it("n'applique que les changements cochés par le validateur", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_MODIFICATION_VALIDER']) }),
      'GET /api/rh/demandes-modification': () => ({
        corps: [
          {
            id: 12, agentId: 5, agent: 'Marie Pierre', matricule: 'M-001', nature: 'DOSSIER', motif: null,
            statut: 'EN_ATTENTE', demandeePar: 'Gestionnaire RH', demandeeLe: '2026-12-11T14:00:00Z',
            decideePar: null, decideeLe: null, motifRefus: null,
            changements: [
              { champ: 'telephone', actuel: '3700-0000', demande: '3711-1111' },
              { champ: 'poste', actuel: 'Comptable', demande: 'Chef comptable' },
            ],
          },
        ],
      }),
      'POST /api/rh/demandes-modification/12/decision': () => ({ corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/rh/modifications')
    await u.click(await screen.findByLabelText('Appliquer : Poste'))
    await u.click(screen.getByRole('button', { name: 'Appliquer 1 changement sur 2' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'POST /api/rh/demandes-modification/12/decision')?.corps).toEqual({
        accepter: true,
        motifRefus: null,
        champs: ['telephone'],
      }),
    )
  })
  it('met le NIF et le téléphone au format et joint les pièces dès la création du dossier', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER']) }),
      'GET /api/rh/agents?page=0': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/entites': () => ({ corps: [{ id: 4, code: 'CPT', libelle: 'Comptabilité', type: 'SERVICE', parentId: null }] }),
      'GET /api/rh/referentiels': () => ({ corps: { communes: [], banques: [] } }),
      'POST /api/rh/agents': () => ({ statut: 201, corps: { agent: { id: 9 } } }),
      'POST /api/rh/agents/9/pieces?categorie=IDENTITE&libelle=CIN': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    afficher('/rh/personnel')
    await u.click(await screen.findByRole('button', { name: 'Nouveau dossier' }))
    const fenetre = within(screen.getByRole('dialog'))
    expect(fenetre.getByLabelText('Matricule')).toBeDisabled()
    await u.type(fenetre.getByLabelText('Nom'), 'Jean')
    await u.type(fenetre.getByLabelText('Prénom'), 'Luc')
    await u.type(fenetre.getByLabelText('NIF'), '0012345678')
    expect(fenetre.getByLabelText('NIF')).toHaveValue('001-234-567-8')
    await u.type(fenetre.getByLabelText('Téléphone : numéro'), '37123456')
    expect(fenetre.getByLabelText('Téléphone : numéro')).toHaveValue('3712-3456')
    await u.selectOptions(fenetre.getByLabelText("Téléphone en cas d'urgence : pays"), 'États-Unis / Canada')
    await u.type(fenetre.getByLabelText("Téléphone en cas d'urgence : numéro"), '305 555 0100')
    await fenetre.findByRole('option', { name: 'Comptabilité' })
    await u.selectOptions(fenetre.getByLabelText('Affectation'), '4')
    await u.type(fenetre.getByLabelText("Date d'entrée à l'ARCA"), '2026-01-05')
    await u.click(fenetre.getByRole('button', { name: 'Ajouter une pièce' }))
    await u.type(fenetre.getByLabelText('Intitulé (facultatif)'), 'CIN')
    await u.upload(fenetre.getByLabelText(/^Fichier/), new File(['x'], 'cin.pdf', { type: 'application/pdf' }))
    await u.click(fenetre.getByRole('button', { name: 'Enregistrer' }))
    await waitFor(() => expect(appels.map((a) => a.cle)).toContain('POST /api/rh/agents'))
    await waitFor(() => expect(appels.some((a) => a.cle.startsWith('POST /api/rh/agents/9/pieces'))).toBe(true))
    expect(appels.find((a) => a.cle === 'POST /api/rh/agents')?.corps).toMatchObject({
      matricule: null,
      nif: '001-234-567-8',
      telephone: '+509 3712-3456',
      telephoneUrgence: '+1 305 555 0100',
    })
    const envoi = appels.find((a) => a.cle.startsWith('POST /api/rh/agents/9/pieces'))?.corps as FormData
    expect((envoi.get('fichier') as File).name).toBe('cin.pdf')
  })
  it('agrandit, réduit puis rouvre le formulaire du dossier sans perdre la saisie', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER']) }),
      'GET /api/rh/agents?page=0': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/entites': () => ({ corps: [] }),
      'GET /api/rh/referentiels': () => ({ corps: { communes: [], banques: [] } }),
    })
    const u = userEvent.setup()
    afficher('/rh/personnel')
    await u.click(await screen.findByRole('button', { name: 'Nouveau dossier' }))
    await u.type(screen.getByLabelText('Nom'), 'Jean')
    await u.click(screen.getByRole('button', { name: 'Agrandir' }))
    expect(document.querySelector('.dialogue-plein-ecran')).not.toBeNull()
    await u.click(screen.getByRole('button', { name: 'Réduire' }))
    expect(screen.getByLabelText('Nom')).not.toBeVisible()
    await u.click(screen.getByRole('button', { name: 'Rouvrir' }))
    expect(screen.getByLabelText('Nom')).toHaveValue('Jean')
  })
  it('agrandit la demande de congé en plein écran puis la rétablit sans perdre la saisie', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/conges?vue=MES_DEMANDES': () => ({ corps: [] }),
      'GET /api/rh/conges/types': () => ({ corps: types }),
      'POST /api/rh/conges/simulation': () => ({ corps: simulation }),
    })
    const u = userEvent.setup()
    afficher('/rh/conges')
    await u.click(await screen.findByRole('button', { name: 'Nouvelle demande' }))
    await u.type(screen.getByLabelText('Motif ou précisions'), 'Voyage')
    await u.click(screen.getByRole('button', { name: 'Agrandir' }))
    expect(document.querySelector('.dialogue-plein-ecran')).not.toBeNull()
    await u.click(screen.getByRole('button', { name: 'Rétablir la taille' }))
    expect(document.querySelector('.dialogue-plein-ecran')).toBeNull()
    await u.click(screen.getByRole('button', { name: 'Réduire' }))
    await u.click(screen.getByRole('button', { name: 'Rouvrir' }))
    expect(screen.getByLabelText('Motif ou précisions')).toHaveValue('Voyage')
  })

  it("affiche le badge de l'agent avec son matricule et son code-barres", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER']) }),
      'GET /api/rh/agents/5/badge': () => ({
        corps: { agentId: 5, matricule: 'PIEM-00012', nom: 'Pierre', prenom: 'Marie', poste: 'Comptable', entite: 'Comptabilité', codeBarreSvg: '<svg xmlns="http://www.w3.org/2000/svg"></svg>' },
      }),
    })
    afficher('/rh/personnel/5/badge')
    expect(await screen.findByText('PIEM-00012')).toBeInTheDocument()
    expect(screen.getByAltText('Code-barres PIEM-00012')).toBeInTheDocument()
    expect(screen.getByText('PIERRE')).toBeInTheDocument()
  })
})
