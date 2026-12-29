/** Discipline, formations suivies, assurance et retraite d'un dossier. */
import { dateFr } from '../composants/outils.ts'
import { plusMois } from './familleCarriere.ts'
import type { StatutEmploi } from './types.ts'

export type TypeSanction =
  | 'BLAME'
  | 'RETENUE_TRAITEMENT'
  | 'SUSPENSION_SEMAINE'
  | 'ABAISSEMENT_ECHELON'
  | 'SUSPENSION_LONGUE'
  | 'RETROGRADATION'
  | 'REVOCATION'
  | 'PREVUE_AU_CONTRAT'

export interface SanctionVue {
  id: number
  type: TypeSanction
  dateDecision: string
  dateNotification: string | null
  motif: string
  dateDebut: string | null
  dateFin: string | null
  joursRetenus: number | null
  autorite: string | null
  acte: string | null
  recours: string | null
  /** Blâme seulement : date d'effacement, ou null si une autre sanction est intervenue depuis. */
  effacementPrevu: string | null
  version: number
}

export interface DisciplineVue {
  /** true : administrateur en « Voir comme cet agent », rien n'est transmis. */
  masquee: boolean
  sanctions: SanctionVue[]
}

export interface FormationVue {
  id: number
  intitule: string
  organisme: string | null
  lieu: string | null
  dateDebut: string
  dateFin: string | null
  certificatObtenu: boolean
  certificat: string | null
  observations: string | null
  version: number
}

export interface FicheProtection {
  assureur: string | null
  numeroAssurance: string | null
  assuranceDebut: string | null
  assuranceFin: string | null
  numeroPension: string | null
  dateRetraitePrevue: string | null
  moisCotisesAilleurs: number | null
  moisSansCotisation: number | null
  /** La rente anticipée est le choix de l'agent : date de sa demande. */
  retraiteAnticipeeDemandeeLe: string | null
  observations: string | null
  version: number
}

export interface ProtectionVue {
  masquee: boolean
  fiche: FicheProtection | null
  /** false : stagiaire ou consultant, que le décret ne vise pas ; aucune date n'est donnée. */
  pensionConcernee: boolean
  /** 55 ou 58 ans ET 60 mois cotisés : la plus tardive des deux dates, calculée d'après le dossier. */
  retraiteAnticipeeLe: string | null
  retraiteNormaleLe: string | null
  age58Le: string | null
  soixanteMoisLe: string | null
  moisCotises: number
}

export const LIBELLES_SANCTION: Record<TypeSanction, string> = {
  BLAME: 'Blâme',
  RETENUE_TRAITEMENT: 'Retenue sur traitement (1 à 5 jours)',
  SUSPENSION_SEMAINE: "Suspension d'une semaine",
  ABAISSEMENT_ECHELON: "Abaissement d'échelon",
  SUSPENSION_LONGUE: 'Suspension de 1 à 3 mois, sans salaire',
  RETROGRADATION: 'Rétrogradation',
  REVOCATION: 'Révocation',
  PREVUE_AU_CONTRAT: 'Sanction prévue au contrat',
}

/** Qui prononce la sanction et ce qu'elle entraîne, rappelés sous le formulaire. */
export const REGLES_SANCTION: Record<TypeSanction, string> = {
  BLAME: 'Prononcé par le supérieur immédiat. Effacé après trois ans sans autre sanction (art. 188 et 189).',
  RETENUE_TRAITEMENT: "Prononcée par le Directeur général, après avis de la RH : 1 à 5 trentièmes du traitement (art. 188).",
  SUSPENSION_SEMAINE: "Prononcée par le Directeur général, après avis de la RH (art. 188).",
  ABAISSEMENT_ECHELON: "Prononcé par le responsable de l'institution (art. 188).",
  SUSPENSION_LONGUE: "Prononcée par le responsable de l'institution, avec retenue de salaire (art. 188).",
  RETROGRADATION: "Prononcée par le responsable de l'institution (art. 188). Le poste du dossier ne change pas tout seul.",
  REVOCATION: "Prononcée par l'autorité qui a nommé l'agent (art. 188). Enregistrez aussi le départ de l'agent.",
  PREVUE_AU_CONTRAT: 'Un contractuel ne reçoit que les sanctions prévues dans son contrat (art. 187).',
}

/** La sanction prévue au contrat ne concerne pas les fonctionnaires. */
export function sanctionsPossibles(statut: StatutEmploi): TypeSanction[] {
  return (Object.keys(LIBELLES_SANCTION) as TypeSanction[]).filter(
    (t) => t !== 'PREVUE_AU_CONTRAT' || statut !== 'FONCTIONNAIRE',
  )
}

export function aUnePeriode(t: TypeSanction): boolean {
  return t === 'SUSPENSION_SEMAINE' || t === 'SUSPENSION_LONGUE' || t === 'PREVUE_AU_CONTRAT'
}

/** Fin proposée quand on choisit le début d'une suspension : une semaine, ou un mois. */
export function finProposee(t: TypeSanction, debut: string): string {
  if (!debut || t === 'PREVUE_AU_CONTRAT') return ''
  return veille(t === 'SUSPENSION_SEMAINE' ? plusJours(debut, 7) : plusMois(debut, 1))
}

function plusJours(iso: string, n: number): string {
  const d = new Date(`${iso}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + n)
  return d.toISOString().slice(0, 10)
}
/** Le jour d'avant. */
const veille = (iso: string) => plusJours(iso, -1)

/** « 3 jours de traitement » ou « du 03/02/2025 au 09/02/2025 ». */
export function dureeSanction(s: SanctionVue): string | null {
  if (s.joursRetenus) return `${s.joursRetenus} jour${s.joursRetenus > 1 ? 's' : ''} de traitement`
  if (s.dateDebut && s.dateFin) return `du ${dateFr(s.dateDebut)} au ${dateFr(s.dateFin)}`
  return s.dateDebut ? `à partir du ${dateFr(s.dateDebut)}` : null
}
