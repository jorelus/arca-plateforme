import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { serveurFactice } from '../test/serveurFactice.ts'
import { dureeSanction, finProposee, sanctionsPossibles, type SanctionVue } from './disciplineProtection.ts'
import type { DroitsDossier } from './familleCarriere.ts'
import FicheDossier from './FicheDossier.tsx'
import type { DossierVue } from './types.ts'

/** Dossier d'essai : un fonctionnaire en activité. */
const dossier = {
  agent: {
    id: 5, matricule: 'PIEM-00012', nom: 'Pierre', prenom: 'Marie', statut: 'ACTIF', statutEmploi: 'FONCTIONNAIRE',
    dateEntree: '2024-10-01', poste: 'Comptable', salaireMensuel: 45000, diplome: 'Licence en gestion', banque: 'BNC',
  },
  periodes: [],
  anciennete: { annees: 2, mois: 2 },
  modifiable: true,
} as unknown as DossierVue

const drh: DroitsDossier = { gerer: true, modifier: true, supprimer: true, proposer: false }
const gestionnaire: DroitsDossier = { gerer: true, modifier: false, supprimer: false, proposer: true }
const blame = {
  id: 3, type: 'BLAME', dateDecision: '2099-01-10', dateNotification: null, motif: 'Absences répétées', dateDebut: null,
  dateFin: null, joursRetenus: null, autorite: 'Chef de service', acte: 'DEC-14', recours: null,
  effacementPrevu: '2102-01-10', version: 0,
}
const echeances = {
  pensionConcernee: true, retraiteAnticipeeLe: '2040-04-12', retraiteNormaleLe: '2043-04-12', age58Le: '2043-04-12',
  soixanteMoisLe: '2029-10-01', moisCotises: 27,
}
/** Carrière d'essai, avec une disponibilité de nature disciplinaire. */
const carriere = {
  evenements: [
    { id: 8, type: 'DISPONIBILITE', dateEffet: '2025-01-01', dateFin: '2025-02-28', motifDisponibilite: 'DISCIPLINE',
      poste: null, grade: null, organisme: null, acte: 'DEC-2', observations: null, version: 0 },
  ],
  position: null,
}
/** Réponses simulées du serveur pour les rubriques du dossier. */
const lecture = {
  'GET /api/rh/agents/5/carriere': () => ({ corps: carriere }),
  'GET /api/rh/agents/5/proches': () => ({ corps: [] }),
  'GET /api/rh/agents/5/sanctions': () => ({ corps: { masquee: false, sanctions: [blame] } }),
  'GET /api/rh/agents/5/prets': () => ({ corps: { masquee: false, prets: [] } }),
  'GET /api/rh/agents/5/formations': () => ({ corps: [] }),
  'GET /api/rh/agents/5/protection': () => ({ corps: { masquee: false, fiche: null, ...echeances } }),
}

afterEach(() => vi.unstubAllGlobals())

describe('Discipline, formations, assurance et retraite du dossier', () => {
  it('propose les durées du décret', () => {
    expect(finProposee('SUSPENSION_SEMAINE', '2025-02-03')).toBe('2025-02-09')
    expect(finProposee('SUSPENSION_LONGUE', '2025-02-03')).toBe('2025-03-02')
    expect(sanctionsPossibles('FONCTIONNAIRE')).not.toContain('PREVUE_AU_CONTRAT')
    expect(sanctionsPossibles('CONTRACTUEL')).toContain('PREVUE_AU_CONTRAT')
    expect(dureeSanction({ ...blame, joursRetenus: 2 } as SanctionVue)).toBe('2 jours de traitement')
  })

  it('range chaque information dans un seul onglet', async () => {
    serveurFactice(lecture)
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    expect(screen.getAllByRole('tab').map((t) => t.textContent?.replace(/\d+$/, ''))).toEqual([
      'Identité et famille', 'Carrière', 'Paie et retraite', 'Formation', 'Congés', 'Discipline', 'Pièces',
    ])
    expect(screen.queryByText('Licence en gestion')).toBeNull()
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    expect(screen.getByRole('heading', { name: 'Paiement du salaire' })).toBeInTheDocument()
    expect(await screen.findByText('12/04/2043')).toBeInTheDocument()
    await u.click(screen.getByRole('tab', { name: 'Formation' }))
    expect(screen.getByText('Licence en gestion')).toBeInTheDocument()
    expect(await screen.findByText('Aucune formation saisie')).toBeInTheDocument()
  })

  it('montre le mode de paiement et le nom des bénéficiaires de la pension', async () => {
    const proche = { id: 1, lien: 'CONJOINT', nom: 'Pierre', prenom: 'Rose', sexe: null, dateNaissance: null,
      telephone: null, aCharge: false, observations: null, version: 0 }
    serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/proches': () => ({ corps: [
        { ...proche, beneficiairePension: true },
        { ...proche, id: 2, lien: 'ENFANT', prenom: 'Anna', beneficiairePension: false },
      ] }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={{ ...dossier, agent: { ...dossier.agent, modePaiement: 'CHEQUE' } }} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    expect(screen.getByText('Chèque')).toBeInTheDocument()
    expect(await screen.findByText('Rose Pierre')).toBeInTheDocument()
    expect(screen.queryByText('Anna Pierre')).toBeNull()
  })

  it('ajoute un bénéficiaire depuis la carte : un proche déjà saisi ou une autre personne', async () => {
    const paul = { id: 1, lien: 'CONJOINT', nom: 'Pierre', prenom: 'Paul', sexe: null, dateNaissance: null,
      telephone: null, aCharge: false, beneficiairePension: false, observations: null, version: 3 }
    const appels = serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/proches': () => ({ corps: [paul] }),
      'PUT /api/rh/agents/5/proches/1?version=3': () => ({ corps: {} }),
      'POST /api/rh/agents/5/proches': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} droits={drh} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    await u.click(await screen.findByRole('button', { name: 'Ajouter un bénéficiaire' }))
    expect(screen.getByLabelText('Personne')).toHaveDisplayValue('Paul Pierre (conjoint(e))')
    expect(screen.getByLabelText("Reçoit la pension en cas de décès de l'agent")).toBeChecked()
    await u.click(screen.getByRole('button', { name: 'Enregistrer' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(appels.find((a) => a.cle.startsWith('PUT'))?.corps).toMatchObject({ nom: 'Pierre', beneficiairePension: true })

    await u.click(screen.getByRole('button', { name: 'Ajouter un bénéficiaire' }))
    await u.selectOptions(screen.getByLabelText('Personne'), 'Une autre personne…')
    await u.selectOptions(screen.getByLabelText("Lien avec l'agent"), 'ENFANT')
    await u.type(screen.getByLabelText(/^Nom/), 'Pierre')
    await u.type(screen.getByLabelText(/^Prénom/), 'Anna')
    await u.click(screen.getByRole('button', { name: 'Ajouter' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(appels.find((a) => a.cle === 'POST /api/rh/agents/5/proches')?.corps).toMatchObject({
      lien: 'ENFANT', prenom: 'Anna', beneficiairePension: true,
    })
  })

  it('suit le décret de 2015 : mois cotisés, pièces à réunir et ayants droit', async () => {
    const mere = { id: 1, lien: 'MERE', nom: 'Pierre', prenom: 'Rose', sexe: null, dateNaissance: null, telephone: null,
      aCharge: true, beneficiairePension: true, observations: null, version: 0 }
    serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/proches': () => ({ corps: [mere] }),
      'GET /api/rh/agents/5/protection': () => ({
        corps: { masquee: false, fiche: null, ...echeances, retraiteNormaleLe: '2045-10-01', retraiteAnticipeeLe: '2045-10-01', soixanteMoisLe: '2045-10-01' },
      }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    expect(await screen.findByText('27 sur 60 demandés, atteints le 01/10/2045')).toBeInTheDocument()
    expect(screen.getByText('12/04/2043')).toBeInTheDocument()
    // Les 60 mois arrivent après 58 ans : aucun départ anticipé possible.
    expect(screen.queryByText('Départ anticipé')).toBeNull()
    expect(await screen.findByText(/N'y a pas droit/)).toBeInTheDocument()
  })

  it('ne donne aucune date de pension à un consultant', async () => {
    serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/protection': () => ({
        corps: { masquee: false, fiche: null, pensionConcernee: false, retraiteAnticipeeLe: null, retraiteNormaleLe: null,
          age58Le: null, soixanteMoisLe: null, moisCotises: 0 },
      }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    expect(await screen.findByText(/vise les fonctionnaires et les contractuels/)).toBeInTheDocument()
    expect(screen.queryByText('Mois cotisés')).toBeNull()
  })

  it("montre les sanctions et la mise en disponibilité d'office saisie dans la carrière", async () => {
    serveurFactice(lecture)
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    await u.click(screen.getByRole('tab', { name: 'Discipline' }))
    expect(await screen.findByText('Motif : Absences répétées')).toBeInTheDocument()
    expect(screen.getByText(/S'efface le 10\/01\/2102/)).toBeInTheDocument()
    expect(await screen.findByText("Mise en disponibilité d'office")).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Ajouter|Modifier|Retirer/ })).toBeNull()
  })

  it('enregistre une suspension avec sa fin calculée', async () => {
    const appels = serveurFactice({ ...lecture, 'POST /api/rh/agents/5/sanctions': () => ({ statut: 201, corps: {} }) })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} droits={drh} />)
    await u.click(screen.getByRole('tab', { name: 'Discipline' }))
    await u.click(await screen.findByRole('button', { name: 'Ajouter une sanction' }))
    const f = within(screen.getByRole('dialog'))
    await u.selectOptions(f.getByLabelText('Sanction'), 'SUSPENSION_SEMAINE')
    await u.type(f.getByLabelText('Date de la décision'), '2025-02-01')
    await u.type(f.getByLabelText('Du'), '2025-02-03')
    await u.type(f.getByLabelText('Motif de la sanction'), 'Retards')
    await u.click(f.getByRole('button', { name: 'Ajouter' }))
    await waitFor(() => expect(appels.some((a) => a.cle.startsWith('POST'))).toBe(true))
    expect(appels.find((a) => a.cle.startsWith('POST'))!.corps).toMatchObject({
      type: 'SUSPENSION_SEMAINE', dateDebut: '2025-02-03', dateFin: '2025-02-09', motif: 'Retards', joursRetenus: null,
    })
  })

  it('le gestionnaire remplit la fiche une fois, puis demande une modification', async () => {
    let fiche: object | null = null
    const appels = serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/protection': () => ({ corps: { masquee: false, fiche, ...echeances } }),
      'POST /api/rh/agents/5/protection': () => {
        fiche = { assureur: 'OFATMA', numeroAssurance: null, assuranceDebut: null, assuranceFin: null,
          numeroPension: 'PC-1', dateRetraitePrevue: null, observations: null, version: 0 }
        return { statut: 201, corps: {} }
      },
      'POST /api/rh/agents/5/protection/demandes-modification': () => ({ statut: 201, corps: {} }),
    })
    const onDemande = vi.fn()
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} droits={gestionnaire} onDemande={onDemande} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    await u.click(await screen.findByRole('button', { name: "Remplir l'assurance et la retraite" }))
    await u.type(screen.getByLabelText('Assureur'), 'OFATMA')
    await u.type(screen.getByLabelText('Numéro de pension'), 'PC-1')
    await u.click(screen.getByRole('button', { name: 'Enregistrer' }))
    expect(await screen.findByText('PC-1')).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Demander une modification' }))
    await u.click(screen.getByRole('button', { name: 'Envoyer la demande' }))
    await waitFor(() => expect(onDemande).toHaveBeenCalled())
    expect(appels.at(-1)!.corps).toMatchObject({ saisie: { assureur: 'OFATMA', numeroPension: 'PC-1' }, motif: null })
  })

  it('montre la mensualité, le solde restant et la fin du prêt', async () => {
    const pret = {
      id: 1, type: 'INTERNE', banqueCode: null, banque: null, montant: 60000, datePret: '2026-09-01', mensualite: 5000,
      etat: 'ACCORDE', motifRefus: null, dateFin: null, soldeReleve: null, soldeAu: null, rembourseLe: null, soldeRestant: 45000, finPrevue: '2027-09-01', version: 0,
    }
    serveurFactice({ ...lecture, 'GET /api/rh/agents/5/prets': () => ({ corps: { masquee: false, peutDemander: false, retenue: { salaire: 40000, retenue: 5000, net: 35000 }, prets: [pret] } }) })
    render(<FicheDossier dossier={dossier} />)
    await userEvent.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    const prets = within(await screen.findByRole('region', { name: 'Prêts' }))
    expect(await prets.findByText('Prêt interne (ARCA)')).toBeInTheDocument()
    expect(prets.getByText(/35\s000,00/)).toBeInTheDocument()
    expect(prets.getByText(/45\s000,00/)).toBeInTheDocument()
    expect(prets.getByText('Fin prévue le 01/09/2027')).toBeInTheDocument()
  })

  it("l'agent demande un prêt interne ou déclare un prêt à la banque", async () => {
    const appels = serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/prets': () => ({
        corps: { masquee: false, peutDemander: true, retenue: { salaire: 40000, retenue: 0, net: 40000 }, prets: [] },
      }),
      'GET /api/rh/referentiels': () => ({ corps: { communes: [], banques: [{ code: 'BNC', libelle: 'BNC' }] } }),
      'POST /api/rh/agents/5/prets/demandes': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    for (const externe of [false, true]) {
      await u.click(await screen.findByRole('button', { name: 'Demander ou déclarer un prêt' }))
      const f = within(screen.getByRole('dialog'))
      if (externe) {
        await u.selectOptions(f.getByLabelText('Type de prêt'), 'BANQUE')
        await f.findByRole('option', { name: 'BNC' })
        await u.selectOptions(f.getByLabelText(/^Banque/), 'BNC')
      }
      await u.type(f.getByLabelText(externe ? /^Montant emprunté/ : /^Montant demandé/), '60000')
      await u.type(f.getByLabelText(/^Remboursé chaque mois/), '5000')
      if (!externe) expect(f.getByText(/Remboursé en 12 mois/)).toHaveTextContent(/35\s000,00/)
      await u.click(f.getByRole('button', { name: externe ? 'Enregistrer' : 'Envoyer la demande' }))
      await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
      expect(appels.filter((a) => a.cle.startsWith('POST')).at(-1)!.corps).toMatchObject({
        type: externe ? 'BANQUE' : 'INTERNE', banqueCode: externe ? 'BNC' : null, montant: 60000, mensualite: 5000,
      })
    }
  })

  it('ajoute un prêt à une banque, sans banque pour un prêt interne', async () => {
    const appels = serveurFactice({
      ...lecture,
      'GET /api/rh/referentiels': () => ({ corps: { communes: [], banques: [{ code: 'BNC', libelle: 'BNC' }] } }),
      'POST /api/rh/agents/5/prets': () => ({ statut: 201, corps: {} }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} droits={drh} />)
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    for (const interne of [false, true]) {
      await u.click(await screen.findByRole('button', { name: 'Ajouter un prêt' }))
      const f = within(screen.getByRole('dialog'))
      if (interne) await u.selectOptions(f.getByLabelText('Type de prêt'), 'INTERNE')
      else {
        await f.findByRole('option', { name: 'BNC' })
        await u.selectOptions(f.getByLabelText('Banque'), 'BNC')
      }
      await u.type(f.getByLabelText('Montant (HTG)'), '40000')
      await u.click(f.getByRole('button', { name: 'Ajouter' }))
      await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
      expect(appels.filter((a) => a.cle.startsWith('POST')).at(-1)!.corps).toMatchObject(
        interne ? { type: 'INTERNE', banqueCode: null, montant: 40000 } : { type: 'BANQUE', banqueCode: 'BNC', montant: 40000 },
      )
    }
  })

  it("masque la discipline et l'assurance pendant l'aperçu d'un compte", async () => {
    serveurFactice({
      ...lecture,
      'GET /api/rh/agents/5/sanctions': () => ({ corps: { masquee: true, sanctions: [] } }),
      'GET /api/rh/agents/5/protection': () => ({ corps: { masquee: true, fiche: null, ...echeances } }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier} />)
    await u.click(screen.getByRole('tab', { name: 'Discipline' }))
    expect(await screen.findByText(/n'est visible que par l'agent et la RH/)).toBeInTheDocument()
    expect(screen.queryByText("Mise en disponibilité d'office")).toBeNull()
    await u.click(screen.getByRole('tab', { name: 'Paie et retraite' }))
    expect(await screen.findByText(/ne sont visibles que par l'agent et la RH/)).toBeInTheDocument()
  })
})
