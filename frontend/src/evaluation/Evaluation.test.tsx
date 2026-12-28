import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import { aFaire, mention, type Campagne, type Evaluation, type LigneEvaluation } from './types.ts'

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

/** Évaluation d'essai, en attente des réponses de l'agent. */
const ligne: LigneEvaluation = {
  id: 5,
  campagneId: 1,
  campagne: 'Évaluation annuelle',
  exercice: '2026-2027',
  agentId: 3,
  agent: 'Marie Pierre',
  matricule: 'PIEM-00012',
  poste: 'Comptable',
  directionId: 4,
  evaluateurId: 9,
  evaluateur: 'Paul Chef',
  statut: 'A_REMPLIR',
  note: null,
  dateLimiteAgent: '2099-01-10',
  dateFin: '2099-01-31',
  campagneOuverte: true,
}
/** Aucune action permise ; chaque test ajoute les siennes. */
const AUCUNE = {
  repondre: false,
  evaluer: false,
  ajouterQuestion: false,
  signer: false,
  connaissancePapier: false,
  renvoyer: false,
  designer: false,
}
const question = { obligatoire: true, propre: false, agentValeur: null, agentTexte: null, superieurValeur: null, superieurTexte: null }
/** Évaluation complète d'essai. */
const evaluation: Evaluation = {
  resume: ligne,
  direction: 'Service comptabilité',
  questions: [
    { ...question, id: 51, rubrique: 'EFFICACITE', libelle: 'Respecte les délais.', type: 'NOTE', repondant: 'LES_DEUX' },
    { ...question, id: 52, rubrique: 'ENTRETIEN', libelle: 'Vos réalisations ?', type: 'TEXTE', repondant: 'AGENT' },
    { ...question, id: 53, rubrique: 'ENTRETIEN', libelle: 'Points forts ?', type: 'TEXTE', repondant: 'SUPERIEUR' },
  ],
  agentSoumisLe: null,
  entretienLe: null,
  appreciation: null,
  objectifs: null,
  besoinsFormation: null,
  evalueLe: null,
  signataire: null,
  codeSignature: null,
  connaissanceLe: null,
  signataireAgent: null,
  codeAgent: null,
  observationsAgent: null,
  mentionDrh: null,
  objectifsPrecedents: null,
  exercicePrecedent: null,
  actions: AUCUNE,
}

describe('Évaluation du personnel', () => {
  it("l'agent répond puis envoie, sans voir les questions du supérieur comme des champs", async () => {
    const vue = { ...evaluation, actions: { ...AUCUNE, repondre: true } }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/evaluations/5': () => ({ corps: vue }),
      'PUT /api/evaluations/5/reponses': () => ({
        corps: { ...evaluation, resume: { ...ligne, statut: 'A_EVALUER' }, agentSoumisLe: '2026-12-22T15:00:00Z' },
      }),
    })
    afficher('/evaluations/5')
    await userEvent.click(await screen.findByRole('radio', { name: '4, Très satisfaisant' }))
    await userEvent.type(screen.getByRole('textbox', { name: 'Vos réalisations ?' }), 'Budget clos')
    expect(screen.queryByRole('textbox', { name: 'Points forts ?' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Envoyer à mon supérieur' }))
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Envoyer' }))
    expect(await screen.findByText('Vos réponses sont envoyées à votre supérieur.')).toBeInTheDocument()
    expect(appels.find((x) => x.cle === 'PUT /api/evaluations/5/reponses')?.corps).toEqual({
      envoyer: true,
      reponses: [
        { questionId: 51, valeur: 4, texte: null },
        { questionId: 52, valeur: null, texte: 'Budget clos' },
      ],
    })
  })

  it("le supérieur ajoute sa question à tous ses subordonnés sans perdre sa saisie", async () => {
    const vue: Evaluation = {
      ...evaluation,
      resume: { ...ligne, statut: 'A_EVALUER' },
      actions: { ...AUCUNE, evaluer: true, ajouterQuestion: true },
    }
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/evaluations/5': () => ({ corps: vue }),
      'POST /api/evaluations/5/questions': () => ({
        corps: {
          ...vue,
          questions: [
            ...vue.questions,
            { ...question, propre: true, id: 54, rubrique: 'ENTRETIEN', libelle: 'Ma question', type: 'TEXTE', repondant: 'SUPERIEUR' },
          ],
        },
      }),
    })
    afficher('/evaluations/5')
    await userEvent.click(await screen.findByRole('radio', { name: '2, À améliorer' }))
    await userEvent.click(screen.getByRole('button', { name: 'Ajouter ma question' }))
    const d = within(screen.getByRole('dialog'))
    await userEvent.type(d.getByLabelText('Question'), 'Ma question')
    await userEvent.click(d.getByRole('checkbox', { name: /tous mes subordonnés/ }))
    await userEvent.click(d.getByRole('button', { name: 'Ajouter' }))
    expect(await screen.findByRole('textbox', { name: 'Ma question' })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: '2, À améliorer' })).toBeChecked()
    expect(appels.find((x) => x.cle === 'POST /api/evaluations/5/questions')?.corps).toMatchObject({
      pourTous: true,
      question: { libelle: 'Ma question', repondant: 'SUPERIEUR' },
    })
  })

  it("la remise signale les réponses manquantes et ne perd rien", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/evaluations/5': () => ({
        corps: { ...evaluation, resume: { ...ligne, statut: 'A_EVALUER' }, actions: { ...AUCUNE, evaluer: true } },
      }),
      'PUT /api/evaluations/5/evaluation': () => ({
        statut: 422,
        corps: { detail: 'Il manque 2 réponses obligatoires.', code: 'REPONSES_MANQUANTES', questions: [51, 53] },
      }),
    })
    afficher('/evaluations/5')
    await userEvent.type(await screen.findByLabelText(/Appréciation générale/), 'Bon travail')
    await userEvent.click(screen.getByRole('button', { name: "Rendre l'évaluation" }))
    const d = within(screen.getByRole('dialog'))
    await userEvent.type(d.getByLabelText(/Signature électronique/), 'secret')
    await userEvent.click(d.getByRole('button', { name: 'Signer et rendre' }))
    expect(await screen.findByText('Il manque 2 réponses obligatoires.')).toBeInTheDocument()
    expect(document.querySelectorAll('.eval-manquante')).toHaveLength(2)
    expect(screen.getByLabelText(/Appréciation générale/)).toHaveValue('Bon travail')
  })

  it('la DRH ouvre une campagne après confirmation', async () => {
    const campagne: Campagne = {
      id: 1,
      libelle: 'Évaluation annuelle',
      exercice: 2026,
      libelleExercice: '2026-2027',
      questionnaireId: 1,
      dateLimiteAgent: '2099-01-10',
      dateFin: '2099-01-31',
      statutsEmploi: ['FONCTIONNAIRE'],
      statut: 'BROUILLON',
      version: 0,
    }
    let statut: Campagne['statut'] = 'BROUILLON'
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['EVALUATION_CONSULTER', 'EVALUATION_GERER']) }),
      'GET /api/evaluations/campagnes/1': () => ({ corps: { ...campagne, statut } }),
      'GET /api/evaluations/campagnes/1/suivi': () => ({
        corps: statut === 'OUVERTE' ? [{ ...ligne, evaluateurId: null, evaluateur: null }] : [],
      }),
      'POST /api/evaluations/campagnes/1/ouverture': () => {
        statut = 'OUVERTE'
        return { corps: { creees: 1 } }
      },
    })
    afficher('/evaluations/campagnes/1')
    await userEvent.click(await screen.findByRole('button', { name: 'Ouvrir la campagne' }))
    expect(appels.some((x) => x.cle.startsWith('POST'))).toBe(false)
    expect(screen.queryByRole('button', { name: 'Supprimer' })).not.toBeInTheDocument()
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Ouvrir' }))
    expect(await screen.findByText('1 évaluation(s) créée(s).')).toBeInTheDocument()
    expect(await screen.findByText(/1 évaluation\(s\) sans évaluateur/)).toBeInTheDocument()
  })

  it('un agent sans rôle ne voit que « Mes évaluations »', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/evaluations/mes-evaluations': () => ({ corps: { miennes: [ligne], aMener: [] } }),
    })
    afficher('/evaluations')
    expect(await screen.findByText('Paul Chef')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Campagnes' })).not.toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText('Mes subordonnés à évaluer')).not.toBeInTheDocument())
  })

  it('compte ce qui attend chacun et nomme les notes', () => {
    const suivante = { ...ligne, statut: 'A_EVALUER' as const }
    expect(aFaire({ miennes: [ligne], aMener: [ligne, suivante] }, '2026-12-22')).toEqual([ligne, suivante])
    expect(aFaire({ miennes: [], aMener: [ligne] }, '2099-01-11')).toHaveLength(1)
    expect(aFaire({ miennes: [{ ...ligne, campagneOuverte: false }], aMener: [] }, '2026-12-22')).toHaveLength(0)
    expect(mention(2.49)).toBe('À améliorer')
    expect(mention(2.5)).toBe('Satisfaisant')
  })

  it("désigne l'évaluateur dans un seul champ, cherché par nom ou fonction", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/evaluations/5': () => ({ corps: { ...evaluation, actions: { ...AUCUNE, designer: true } } }),
      'GET /api/evaluations/evaluateurs': () => ({
        corps: [
          { id: 9, nom: 'Paul Chef', fonction: 'Chef de service' },
          { id: 11, nom: 'Rose Directrice', fonction: 'Directrice financière' },
        ],
      }),
      'PUT /api/evaluations/5/evaluateur': () => ({ corps: evaluation }),
    })
    const u = userEvent.setup()
    afficher('/evaluations/5')
    await u.click(await screen.findByRole('button', { name: /évaluateur/i }))
    const dialogue = await screen.findByRole('dialog')
    expect(within(dialogue).queryByRole('searchbox')).not.toBeInTheDocument()
    await u.type(within(dialogue).getByRole('combobox', { name: /Évaluateur/ }), 'financiere')
    await u.click(await within(dialogue).findByRole('option', { name: /Rose Directrice/ }))
    await u.click(within(dialogue).getByRole('button', { name: 'Désigner' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'PUT /api/evaluations/5/evaluateur')?.corps).toEqual({ utilisateurId: 11 }),
    )
  })
})
