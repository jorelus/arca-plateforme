/** Famille et événements de carrière d'un dossier (décret du 17 mai 2005, art. 58 à 64 et 127 à 143). */
import type { StatutEmploi } from './types.ts'

export type LienProche = 'CONJOINT' | 'ENFANT' | 'PERE' | 'MERE' | 'FRERE_SOEUR' | 'AUTRE'
export type TypeEvenement =
  | 'PROLONGATION_STAGE'
  | 'TITULARISATION'
  | 'PROMOTION'
  | 'DETACHEMENT'
  | 'DISPONIBILITE'
  | 'REINTEGRATION'
export type MotifDisponibilite = 'CONVENANCES' | 'FORMATION' | 'DISCIPLINE' | 'DETENTION' | 'SUITE_MALADIE'

export interface ProcheVue {
  id: number
  lien: LienProche
  nom: string
  prenom: string
  sexe: string | null
  dateNaissance: string | null
  telephone: string | null
  aCharge: boolean
  /** Reçoit la pension au décès de l'agent. */
  beneficiairePension?: boolean
  /** Enfant majeur frappé d'une incapacité absolue de travailler. */
  incapacite?: boolean
  observations: string | null
  version: number
}

export interface EvenementVue {
  id: number
  type: TypeEvenement
  dateEffet: string
  dateFin: string | null
  motifDisponibilite: MotifDisponibilite | null
  poste: string | null
  grade: string | null
  organisme: string | null
  acte: string | null
  observations: string | null
  version: number
}

export interface CarriereVue {
  evenements: EvenementVue[]
  /** Position hors activité à ce jour ; echue : date de fin passée, réintégration à enregistrer. */
  position: { type: 'DETACHEMENT' | 'DISPONIBILITE'; depuis: string; jusquau: string | null; echue: boolean } | null
}

/** Ce que l'utilisateur peut faire sur le dossier ouvert ; absent : lecture seule. */
export interface DroitsDossier {
  gerer: boolean
  modifier: boolean
  supprimer: boolean
  proposer: boolean
}

export const LIBELLES_LIEN: Record<LienProche, string> = {
  CONJOINT: 'Conjoint(e)',
  ENFANT: 'Enfant',
  PERE: 'Père',
  MERE: 'Mère',
  FRERE_SOEUR: 'Frère ou sœur',
  AUTRE: 'Autre',
}
export const LIBELLES_EVENEMENT: Record<TypeEvenement, string> = {
  PROLONGATION_STAGE: 'Prolongation de stage',
  TITULARISATION: 'Titularisation (fin de stage)',
  PROMOTION: 'Promotion',
  DETACHEMENT: 'Détachement',
  DISPONIBILITE: 'Mise en disponibilité',
  REINTEGRATION: 'Réintégration',
}
export const LIBELLES_MOTIF_DISPONIBILITE: Record<MotifDisponibilite, string> = {
  CONVENANCES: 'Convenances personnelles',
  FORMATION: 'Formation à titre personnel',
  DISCIPLINE: 'Mesure disciplinaire',
  DETENTION: 'Détention préventive',
  SUITE_MALADIE: 'Suite à un congé de longue maladie',
}

/** Règle du décret rappelée sous le formulaire. */
export function regleDuree(type: TypeEvenement, motif: MotifDisponibilite | ''): string | null {
  if (type === 'PROLONGATION_STAGE') return 'Six mois au plus (art. 59 et 63).'
  if (type === 'DETACHEMENT') return 'Deux ans au plus, renouvelables (art. 130).'
  if (type !== 'DISPONIBILITE') return null
  switch (motif) {
    case 'CONVENANCES':
      return 'Un an au plus, renouvelable une seule fois (art. 138). La réintégration se demande au moins deux mois avant la fin (art. 141).'
    case 'FORMATION':
      return 'Pour la durée de la formation (art. 139).'
    case 'DISCIPLINE':
      return 'Trois mois au plus (art. 140).'
    case 'DETENTION':
      return "Jusqu'à la mise en liberté (art. 140) : la date de fin peut rester vide."
    default:
      return null
  }
}

/** Détachement et disponibilité ne concernent que les fonctionnaires, la prolongation que les stagiaires. */
export function typesPossibles(statut: StatutEmploi): TypeEvenement[] {
  return (Object.keys(LIBELLES_EVENEMENT) as TypeEvenement[]).filter((t) =>
    t === 'DETACHEMENT' || t === 'DISPONIBILITE' || t === 'REINTEGRATION' ? statut === 'FONCTIONNAIRE' : true,
  )
}

/** Âge révolu à la date du jour (AAAA-MM-JJ). */
export function age(naissance: string, jour: string): number {
  return Number(jour.slice(0, 4)) - Number(naissance.slice(0, 4)) - (jour.slice(5) < naissance.slice(5) ? 1 : 0)
}

/** Date ISO avancée de n mois (fin de mois respectée). */
export function plusMois(iso: string, n: number): string {
  const [a, m, j] = iso.split('-').map(Number)
  const dernier = new Date(Date.UTC(a, m - 1 + n + 1, 0)).getUTCDate()
  return new Date(Date.UTC(a, m - 1 + n, Math.min(j, dernier))).toISOString().slice(0, 10)
}

/** Liens qui ouvrent droit à la pension de l'agent décédé (décret du 9 octobre 2015, art. 12). */
export const LIENS_PENSION: LienProche[] = ['CONJOINT', 'ENFANT']

/** Condition du décret du 9 octobre 2015 (art. 11, 12 et 14) pour ce bénéficiaire, à ce jour. */
export function conditionPension(p: ProcheVue, etatCivil: string | null, jour: string): string {
  if (p.lien === 'CONJOINT') {
    return etatCivil && etatCivil !== 'MARIE'
      ? "N'y a pas droit : seul le conjoint marié est prévu"
      : "Tant qu'il ou elle ne se remarie pas"
  }
  if (p.lien !== 'ENFANT') return "N'y a pas droit : le décret prévoit le conjoint marié et les enfants"
  if (p.incapacite) return 'Incapacité de travailler : certificat médical à fournir'
  if (!p.dateNaissance) return 'Date de naissance à compléter'
  const ans = age(p.dateNaissance, jour)
  if (ans < 18) return "Jusqu'à 18 ans, ou 25 ans avec une attestation scolaire"
  return ans < 25 ? "Jusqu'à 25 ans, avec une attestation scolaire" : "N'y a plus droit depuis ses 25 ans"
}
