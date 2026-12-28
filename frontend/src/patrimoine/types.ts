export type Domaine = 'INFORMATIQUE' | 'LOGISTIQUE'
export type StatutBien = 'EN_SERVICE' | 'EN_REPARATION' | 'REFORME'
export type TypeBeneficiaire = 'AGENT' | 'DIRECTION' | 'LIEU'
export type StatutIntervention = 'OUVERTE' | 'EN_COURS' | 'RESOLUE' | 'ANNULEE'
export type NatureMaintenance = 'PREVENTIVE' | 'CORRECTIVE'
export type TypeLicence = 'PERPETUELLE' | 'ABONNEMENT'

export const LIBELLES_DOMAINE: Record<Domaine, string> = {
  INFORMATIQUE: 'Informatique',
  LOGISTIQUE: 'Logistique (mobilier, équipements)',
}
export const LIBELLES_STATUT_BIEN: Record<StatutBien, string> = {
  EN_SERVICE: 'En service',
  EN_REPARATION: 'En réparation',
  REFORME: 'Réformé',
}
export const LIBELLES_BENEFICIAIRE: Record<TypeBeneficiaire, string> = {
  AGENT: 'Un agent',
  DIRECTION: 'Une direction ou un service',
  LIEU: 'Un lieu',
}
export const LIBELLES_STATUT_INTERVENTION: Record<StatutIntervention, string> = {
  OUVERTE: 'Ouverte',
  EN_COURS: 'En cours',
  RESOLUE: 'Résolue',
  ANNULEE: 'Annulée',
}
export const LIBELLES_NATURE: Record<NatureMaintenance, string> = {
  PREVENTIVE: 'Préventive (entretien)',
  CORRECTIVE: 'Corrective (réparation)',
}
export const LIBELLES_TYPE_LICENCE: Record<TypeLicence, string> = {
  PERPETUELLE: 'Perpétuelle',
  ABONNEMENT: 'Abonnement',
}
export const LIBELLES_STATUT_PIECE: Record<string, string> = {
  DEMANDEE: 'À servir',
  SERVIE: 'Servie',
  REFUSEE: 'Refusée',
}

export interface Categorie {
  id: number
  code: string
  libelle: string
  domaine: Domaine
  champsInformatiques: boolean
  actif: boolean
  version: number
}

export interface Lieu {
  id: number
  libelle: string
  batiment: string | null
  etage: string | null
  directionId: number | null
  actif: boolean
  version: number
}

export interface BienResume {
  id: number
  numeroInventaire: string
  categorie: string
  domaine: Domaine
  libelle: string
  numeroSerie: string | null
  statut: StatutBien
  lieu: string | null
  affecteA: string | null
}

export interface PageBiens {
  elements: BienResume[]
  total: number
  page: number
  pages: number
}

export interface AffectationVue {
  id: number
  type: TypeBeneficiaire
  beneficiaire: string
  dateDebut: string
  dateFin: string | null
  observations: string | null
  observationsFin: string | null
}

export interface FicheBien {
  id: number
  numeroInventaire: string
  numeroRepris: boolean
  categorieId: number
  categorie: string
  domaine: Domaine
  champsInformatiques: boolean
  designation: string
  marque: string | null
  modele: string | null
  numeroSerie: string | null
  dateAchat: string | null
  fournisseur: string | null
  valeurAchat: number | null
  finGarantie: string | null
  statut: StatutBien
  lieuId: number | null
  lieu: string | null
  directionId: number
  direction: string | null
  observations: string | null
  nomReseau: string | null
  adresseMac: string | null
  systemeExploitation: string | null
  processeur: string | null
  memoire: string | null
  stockage: string | null
  dateReforme: string | null
  decisionReforme: string | null
  motifReforme: string | null
  affectationEnCours: AffectationVue | null
  historique: AffectationVue[]
  modifiable: boolean
  version: number
}

export interface BienConfie {
  id: number
  numeroInventaire: string
  categorie: string
  libelle: string
  numeroSerie: string | null
  statut: StatutBien
  depuis: string
}

export interface AgentChoix {
  id: number
  matricule: string
  nomComplet: string
  direction: string | null
}

export interface Intervention {
  id: number
  bienId: number | null
  bien: string | null
  domaine: Domaine
  objet: string
  description: string | null
  urgente: boolean
  statut: StatutIntervention
  demandeur: string | null
  prisEnChargePar: string | null
  resolution: string | null
  creeLe: string
  clotureeLe: string | null
  version: number
}

export interface Maintenance {
  id: number
  interventionId: number | null
  nature: NatureMaintenance
  dateDebut: string
  dateFin: string | null
  prestataire: string | null
  description: string | null
  cout: number | null
  /** Nombre de factures jointes. */
  factures: number
}

/** Ce qu'une facture justifie, et l'adresse correspondante de l'API. */
export const LIBELLES_OBJET_FACTURE = { BIEN: 'Bien', LICENCE: 'Licence', MAINTENANCE: 'Réparation ou entretien' }
export type ObjetFacture = keyof typeof LIBELLES_OBJET_FACTURE
export const ADRESSES_FACTURE: Record<ObjetFacture, string> = { BIEN: 'biens', LICENCE: 'licences', MAINTENANCE: 'maintenances' }

/** Achat ou réparation du Patrimoine ; `bienId` est absent pour une licence. */
export interface Achat {
  objet: ObjetFacture
  id: number
  bienId: number | null
  reference: string | null
  libelle: string
  date: string | null
  fournisseur: string | null
  montant: number | null
  factures: number
  modifiable: boolean
}

export interface Piece {
  id: number
  maintenanceId: number
  bienId: number
  numeroInventaire: string
  bien: string
  articleId: number
  article: string
  unite: string | null
  quantite: number
  quantiteServie: number
  statut: string
  motifRefus: string | null
  traiteeLe: string | null
}

export interface ArticleChoix {
  id: number
  code: string
  libelle: string
  unite: string | null
}

export interface Logiciel {
  id: number
  nom: string
  editeur: string | null
  description: string | null
  actif: boolean
  version: number
}

export interface Poste {
  id: number
  bienId: number | null
  agentId: number | null
  titulaire: string | null
  dateDebut: string
  dateFin: string | null
}

export interface Licence {
  id: number
  logicielId: number
  logiciel: string
  reference: string | null
  type: TypeLicence
  postes: number
  postesUtilises: number
  dateAchat: string | null
  dateExpiration: string | null
  fournisseur: string | null
  cout: number | null
  directionId: number | null
  observations: string | null
  active: boolean
  postesPris: Poste[]
  /** Nombre de factures jointes. */
  factures: number
  version: number
}

export interface Echeance {
  nature: 'GARANTIE' | 'LICENCE'
  objetId: number
  reference: string | null
  libelle: string
  date: string
  joursRestants: number
}

export interface RapportImport {
  lignes: number
  simulation: boolean
  numerosCrees: string[]
  affectations: number
  erreurs: { ligne: number; message: string }[]
}

export interface Etiquette {
  id: number
  numeroInventaire: string
  libelle: string
  categorie: string
  qrSvg: string
}
