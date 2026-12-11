/** Types de l'API du module Certificats d'agrément. */

export interface PageVue<T> {
  elements: T[]
  total: number
  page: number
  pages: number
}

export type StatutCompagnie = 'AGREEE' | 'SUSPENDUE' | 'RETIREE' | 'ANNULEE'
export type StatutCertificat = 'VALIDE' | 'SUSPENDU' | 'RETIRE' | 'ANNULE'
export type NatureDecision = 'APPROBATION' | 'SUSPENSION' | 'LEVEE_SUSPENSION' | 'RETRAIT'

export const LIBELLES_STATUT_COMPAGNIE: Record<StatutCompagnie, string> = {
  AGREEE: 'Agréée',
  SUSPENDUE: 'Suspendue',
  RETIREE: 'Agrément retiré',
  ANNULEE: 'Fiche annulée',
}

export const LIBELLES_STATUT_CERTIFICAT: Record<StatutCertificat, string> = {
  VALIDE: 'Valide',
  SUSPENDU: 'Suspendu',
  RETIRE: 'Retiré',
  ANNULE: 'Annulé',
}

export const LIBELLES_DECISION: Record<NatureDecision, string> = {
  APPROBATION: 'Approbation',
  SUSPENSION: 'Suspension',
  LEVEE_SUSPENSION: 'Levée de la suspension',
  RETRAIT: "Retrait de l'agrément",
}

export interface TypeCompagnie {
  id: number
  code: string
  libelle: string
  actif: boolean
  version: number
}

export interface Compagnie {
  id: number
  raisonSociale: string
  nomNormalise: string
  sigle: string | null
  typeId: number
  typeLibelle: string
  identifiantLegal: string | null
  adresse: string | null
  telephone: string | null
  courriel: string | null
  representant: string | null
  sysadecId: string | null
  statut: StatutCompagnie
  ficheControlee: boolean
  motifAnnulation: string | null
  directionId: number
  creeLe: string
  version: number
}

export interface Decision {
  id: number
  nature: NatureDecision
  reference: string
  dateDecision: string
  observations: string | null
  creeLe: string
}

export interface CertificatResume {
  id: number
  numero: string
  compagnieId: number
  raisonSociale: string
  typeId: number
  typeLibelle: string
  dateEmission: string
  statut: StatutCertificat
  directionId: number
  version: number
}

export type ActionFiche = 'MODIFIER' | 'DECISION' | 'ANNULER_FICHE' | 'CONTROLER' | 'GENERER_CERTIFICAT'

export interface FicheCompagnie {
  compagnie: Compagnie
  decisions: Decision[]
  approbationEnVigueur: Decision | null
  actions: ActionFiche[]
  complements: { certificats?: CertificatResume[] }
}

export interface Doublon {
  id: number
  raisonSociale: string
  typeLibelle: string
  statut: StatutCompagnie
  motif: 'MEME_NOM' | 'MEME_IDENTIFIANT'
}

export interface Impression {
  id: number
  nature: 'ORIGINAL' | 'DUPLICATA'
  motif: string | null
  empreinteSha256: string
  imprimeLe: string
  imprimePar: number | null
}

export interface DetailCertificat {
  certificat: CertificatResume
  titre: string
  texte: string
  mentionBas: string | null
  signataireNom: string
  signataireFonction: string
  motifAnnulation: string | null
  annuleLe: string | null
  impressions: Impression[]
  actions: ('REIMPRIMER' | 'ANNULER')[]
}

export interface Correspondance {
  id: number
  raisonSociale: string
  sigle: string | null
  typeLibelle: string
  statut: StatutCompagnie
  ressemblance: number
}

export interface Disponibilite {
  nom: string
  nomNormalise: string
  resultat: 'DISPONIBLE' | 'INDISPONIBLE' | 'A_VERIFIER'
  seuil: number
  identiques: Correspondance[]
  similaires: Correspondance[]
}

export interface Modele {
  id: number
  typeId: number
  typeLibelle: string
  titre: string
  texte: string
  mentionBas: string | null
  actif: boolean
  modifieLe: string
  version: number
}

export interface Parametres {
  signataireNom: string | null
  signataireFonction: string | null
  seuilSimilarite: number
  formatNumero: string
  version: number
}

export interface ImportSysadec {
  id: number
  source: string
  debut: string
  fin: string | null
  statut: 'EN_COURS' | 'REUSSI' | 'ECHEC'
  lues: number
  nouveautes: number
  changements: number
  disparues: number
  message: string | null
}

export interface EcartSysadec {
  id: number
  sysadecId: string
  nature: 'NOUVELLE' | 'CHANGEMENT' | 'DISPARUE'
  compagnieId: number | null
  donnees: Record<string, unknown>
  differences: Record<string, unknown> | null
  statut: 'EN_ATTENTE' | 'ACCEPTE' | 'REJETE' | 'DEPASSE'
  motif: string | null
  detecteLe: string
  traiteLe: string | null
  version: number
}

export interface PublicationSite {
  id: number
  debut: string
  fin: string | null
  statut: 'EN_COURS' | 'REUSSIE' | 'ECHEC' | 'NON_CONFIGUREE'
  destination: string
  nombre: number
  empreinteSha256: string | null
  message: string | null
  lancePar: number | null
}

export interface PublicationsSite {
  destination: string
  configuree: boolean
  nombreActuel: number
  publications: PublicationSite[]
}
