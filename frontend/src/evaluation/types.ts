import type { NomIcone } from '../composants/Icone.tsx'
import type { Teinte } from '../composants/Fiche.tsx'
import type { StatutEmploi } from '../rh/types.ts'

export type Rubrique = 'CONNAISSANCES' | 'EFFICACITE' | 'ORGANISATION' | 'QUALITES' | 'ENTRETIEN'
export type TypeQuestion = 'NOTE' | 'TEXTE' | 'OUI_NON'
export type Repondant = 'AGENT' | 'SUPERIEUR' | 'LES_DEUX'
export type StatutCampagne = 'BROUILLON' | 'OUVERTE' | 'CLOSE'
export type StatutEvaluation = 'A_REMPLIR' | 'A_EVALUER' | 'A_SIGNER' | 'CLOTUREE'

/** Les quatre premières rubriques sont les critères de l'article 72 du décret de 2005. */
export const RUBRIQUES: Record<Rubrique, { libelle: string; icone: NomIcone; teinte: Teinte }> = {
  CONNAISSANCES: { libelle: 'Connaissances professionnelles', icone: 'diplome', teinte: 'bleu' },
  EFFICACITE: { libelle: 'Efficacité', icone: 'valide', teinte: 'vert' },
  ORGANISATION: { libelle: "Sens de l'organisation et méthode de travail", icone: 'calendrier', teinte: 'violet' },
  QUALITES: { libelle: "Qualités dans l'exécution du service", icone: 'utilisateurs', teinte: 'ambre' },
  ENTRETIEN: { libelle: 'Bilan et entretien', icone: 'commentaire', teinte: 'sarcelle' },
}
export const ORDRE_RUBRIQUES = Object.keys(RUBRIQUES) as Rubrique[]

export const LIBELLES_TYPE: Record<TypeQuestion, string> = {
  NOTE: 'Note de 1 à 5',
  TEXTE: 'Texte libre',
  OUI_NON: 'Oui ou non',
}
export const LIBELLES_REPONDANT: Record<Repondant, string> = {
  AGENT: "L'agent",
  SUPERIEUR: 'Le supérieur',
  LES_DEUX: 'Les deux',
}
export const LIBELLES_STATUT: Record<StatutEvaluation, string> = {
  A_REMPLIR: "Attend l'agent",
  A_EVALUER: 'Attend le supérieur',
  A_SIGNER: "À signer par l'agent",
  CLOTUREE: 'Clôturée',
}
export const LIBELLES_CAMPAGNE: Record<StatutCampagne, string> = {
  BROUILLON: 'Brouillon',
  OUVERTE: 'Ouverte',
  CLOSE: 'Close',
}
export const ECHELLE = ['Insuffisant', 'À améliorer', 'Satisfaisant', 'Très satisfaisant', 'Excellent']

/** Mention d'une note moyenne : celle du niveau le plus proche. */
export function mention(note: number): string {
  return ECHELLE[Math.min(5, Math.max(1, Math.round(note))) - 1]
}

export function noteFr(note: number): string {
  return note.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export interface SaisieQuestion {
  rubrique: Rubrique
  libelle: string
  type: TypeQuestion
  repondant: Repondant
  obligatoire: boolean
}
/** Question vierge, ajoutée par le bouton « Ajouter une question ». */
export const QUESTION_VIDE: SaisieQuestion = {
  rubrique: 'ENTRETIEN',
  libelle: '',
  type: 'TEXTE',
  repondant: 'AGENT',
  obligatoire: true,
}

export interface Questionnaire {
  id: number
  intitule: string
  description: string | null
  actif: boolean
  questions: (SaisieQuestion & { id: number })[]
  version: number
}
export interface Campagne {
  id: number
  libelle: string
  exercice: number
  libelleExercice: string
  questionnaireId: number
  dateLimiteAgent: string
  dateFin: string
  statutsEmploi: StatutEmploi[]
  statut: StatutCampagne
  version: number
}
export interface LigneEvaluation {
  id: number
  campagneId: number
  campagne: string
  exercice: string
  agentId: number
  agent: string
  matricule: string
  poste: string | null
  directionId: number
  evaluateurId: number | null
  evaluateur: string | null
  statut: StatutEvaluation
  note: number | null
  dateLimiteAgent: string
  dateFin: string
  campagneOuverte: boolean
}
export interface MesEvaluations {
  miennes: LigneEvaluation[]
  aMener: LigneEvaluation[]
}
export interface QuestionPosee extends SaisieQuestion {
  id: number
  propre: boolean
  agentValeur: number | null
  agentTexte: string | null
  superieurValeur: number | null
  superieurTexte: string | null
}
export interface Evaluation {
  resume: LigneEvaluation
  direction: string | null
  questions: QuestionPosee[]
  agentSoumisLe: string | null
  entretienLe: string | null
  appreciation: string | null
  objectifs: string | null
  besoinsFormation: string | null
  evalueLe: string | null
  signataire: string | null
  codeSignature: string | null
  connaissanceLe: string | null
  signataireAgent: string | null
  codeAgent: string | null
  observationsAgent: string | null
  mentionDrh: string | null
  objectifsPrecedents: string | null
  exercicePrecedent: string | null
  actions: {
    repondre: boolean
    evaluer: boolean
    ajouterQuestion: boolean
    signer: boolean
    connaissancePapier: boolean
    renvoyer: boolean
    designer: boolean
  }
}
export interface AlerteNegative {
  agentId: number
  agent: string
  evaluationId: number
}

/** Ce qui attend la personne connectée : ses réponses, sa signature, ses subordonnés à évaluer. */
export function aFaire(m: MesEvaluations, aujourdhui: string): LigneEvaluation[] {
  return [
    ...m.miennes.filter((l) => l.campagneOuverte && (l.statut === 'A_REMPLIR' || l.statut === 'A_SIGNER')),
    ...m.aMener.filter(
      (l) =>
        l.campagneOuverte &&
        (l.statut === 'A_EVALUER' || (l.statut === 'A_REMPLIR' && l.dateLimiteAgent < aujourdhui)),
    ),
  ]
}
