import type { RecuReception } from '../composants/receptions.ts'
import type { SignatairePapier, PapierSigne } from '../rh/decisionPapier.ts'

export type StatutVehicule = 'EN_SERVICE' | 'EN_ENTRETIEN' | 'HORS_SERVICE' | 'REFORME'
export type TypeVehicule = 'VOITURE' | 'TOUT_TERRAIN' | 'PICK_UP' | 'MINIBUS' | 'CAMION' | 'MOTO' | 'AUTRE'
export type Carburant = 'GAZOLINE' | 'DIESEL' | 'HYBRIDE' | 'ELECTRIQUE'
export type TypeEntretien = 'VIDANGE' | 'REVISION' | 'REPARATION' | 'AUTRE'
export type StatutEntretien = 'PLANIFIE' | 'EN_COURS' | 'TERMINE'
export type TypeDocument = 'ASSURANCE' | 'VIGNETTE' | 'IMMATRICULATION' | 'VITRES_TEINTEES' | 'INSPECTION' | 'AUTRE'
export type TypeRemplacement = 'BATTERIE' | 'PNEU' | 'FILTRE' | 'FREINS' | 'COURROIE' | 'BOUGIE' | 'AMORTISSEUR' | 'AUTRE'
export type PositionPneu = 'AVANT_GAUCHE' | 'AVANT_DROIT' | 'ARRIERE_GAUCHE' | 'ARRIERE_DROIT' | 'SECOURS'
export type StatutDemande =
  | 'SOUMISE'
  | 'VALIDEE_DIRECTION'
  | 'VALIDEE'
  | 'ATTRIBUEE'
  | 'CLOTUREE'
  | 'REFUSEE'
  | 'ANNULEE'
export type EtatEcheance = 'DEPASSEE' | 'PROCHE' | 'A_VENIR'

export const LIBELLES_STATUT: Record<StatutVehicule, string> = {
  EN_SERVICE: 'En service',
  EN_ENTRETIEN: 'En entretien',
  HORS_SERVICE: 'Hors service',
  REFORME: 'Réformé',
}
export const LIBELLES_TYPE: Record<TypeVehicule, string> = {
  VOITURE: 'Voiture',
  TOUT_TERRAIN: 'Tout-terrain',
  PICK_UP: 'Pick-up',
  MINIBUS: 'Minibus',
  CAMION: 'Camion',
  MOTO: 'Moto',
  AUTRE: 'Autre',
}
export const LIBELLES_CARBURANT: Record<Carburant, string> = {
  GAZOLINE: 'Gazoline',
  DIESEL: 'Diesel',
  HYBRIDE: 'Hybride',
  ELECTRIQUE: 'Électrique',
}
export const LIBELLES_ENTRETIEN: Record<TypeEntretien, string> = {
  VIDANGE: 'Vidange',
  REVISION: 'Révision',
  REPARATION: 'Réparation',
  AUTRE: 'Autre',
}
export const LIBELLES_STATUT_ENTRETIEN: Record<StatutEntretien, string> = {
  PLANIFIE: 'Prévu',
  EN_COURS: 'Au garage',
  TERMINE: 'Terminé',
}
export const LIBELLES_DOCUMENT: Record<TypeDocument, string> = {
  ASSURANCE: 'Assurance auto',
  VIGNETTE: 'Vignette',
  IMMATRICULATION: "Plaque d'immatriculation",
  VITRES_TEINTEES: 'Autorisation de vitres teintées',
  INSPECTION: 'Inspection',
  AUTRE: 'Autre document',
}
export const LIBELLES_REMPLACEMENT: Record<TypeRemplacement, string> = {
  BATTERIE: 'Batterie',
  PNEU: 'Pneu',
  FILTRE: 'Filtre',
  FREINS: 'Freins',
  COURROIE: 'Courroie',
  BOUGIE: 'Bougie',
  AMORTISSEUR: 'Amortisseur',
  AUTRE: 'Autre pièce',
}
export const LIBELLES_POSITION: Record<PositionPneu, string> = {
  AVANT_GAUCHE: 'Avant gauche',
  AVANT_DROIT: 'Avant droit',
  ARRIERE_GAUCHE: 'Arrière gauche',
  ARRIERE_DROIT: 'Arrière droit',
  SECOURS: 'Secours',
}
export const LIBELLES_DEMANDE: Record<StatutDemande, string> = {
  SOUMISE: 'À valider par le directeur',
  VALIDEE_DIRECTION: 'En attente de la validation finale',
  VALIDEE: 'Véhicule à attribuer',
  ATTRIBUEE: 'Véhicule attribué',
  CLOTUREE: 'Terminée',
  REFUSEE: 'Refusée',
  ANNULEE: 'Annulée',
}
export const LIBELLES_ETAPE: Record<string, string> = {
  SOUMISSION: 'Demande envoyée',
  MODIFICATION: 'Demande modifiée',
  VALIDATION_DIRECTEUR: 'Validée par la direction',
  VALIDATION_FINALE: 'Validation finale',
  REFUS: 'Refusée',
  ATTRIBUTION: 'Véhicule attribué',
  CONTROLE_DEPART: 'Véhicule contrôlé avant le départ',
  RETOUR: 'Retour de mission',
  ANNULATION: 'Annulée',
}
export const LIBELLES_ORIGINE: Record<string, string> = {
  INITIAL: 'Entrée au parc',
  RELEVE: 'Relevé',
  MISSION: 'Retour de mission',
  ENTRETIEN: 'Sortie du garage',
  CARBURANT: 'Bon de carburant',
  CORRECTION: 'Correction',
}
export const LIBELLES_ETAT: Record<EtatEcheance, string> = {
  DEPASSEE: 'Dépassée',
  PROCHE: 'Proche',
  A_VENIR: 'À venir',
}

/** Valeurs des bons de carburant, en gourdes. */
export const VALEURS_BONS = [250, 500, 1000, 2500, 5000, 10000]

export interface LigneVehicule {
  id: number
  immatriculation: string
  libelle: string
  type: TypeVehicule
  annee: number | null
  places: number | null
  kilometrage: number
  statut: StatutVehicule
  affecteA: string | null
  enMissionA: string | null
  echeance: EtatEcheance | null
}

export interface Affectation {
  id: number
  type: 'AGENT' | 'DIRECTION'
  beneficiaire: string
  dateDebut: string
  dateFin: string | null
  observations: string | null
  observationsFin: string | null
}

export interface MissionVehicule {
  id: number
  destination: string
  direction: string
  depart: string
  retour: string
  conducteur: string | null
  statut: StatutDemande
  kilometrageDepart: number | null
  kilometrageRetour: number | null
  retourEffectif: string | null
  probleme: string | null
}

export interface Entretien {
  id: number
  vehiculeId: number
  type: TypeEntretien
  statut: StatutEntretien
  dateDebut: string
  dateFinPrevue: string | null
  dateFin: string | null
  garage: string | null
  travaux: string
  kilometrage: number | null
  cout: number | null
  prochainKilometrage: number | null
  prochaineDate: string | null
  version: number
  /** Demande de réparation qui suit cet entretien. */
  reparationId?: number | null
}

export interface Remplacement {
  id: number
  type: TypeRemplacement
  position: PositionPneu | null
  designation: string | null
  quantite: number
  libelle: string
  date: string
  kilometrage: number | null
  reference: string | null
  fournisseur: string | null
  cout: number | null
  prochainKilometrage: number | null
  prochaineDate: string | null
  version: number
}

export interface FichierJoint {
  id: number
  nom: string
  typeMime: string
  taille: number
  /** Faux pour une facture ajoutée un autre jour : elle est gardée. */
  retirable?: boolean
}

export const LIBELLES_ACHAT = {
  VEHICULE: 'Achat de véhicule',
  BONS: 'Paquet de bons',
  PLEIN: 'Plein payé directement',
  RESERVE: 'Carburant pour la réserve',
  GENERATRICE: 'Carburant de génératrice',
  ENTRETIEN: 'Entretien',
  REPARATION: 'Réparation',
  PIECE: 'Pièce changée',
  PAPIER: 'Assurance et papiers',
  ACCIDENT: 'Accident ou panne',
}
export type NatureAchat = keyof typeof LIBELLES_ACHAT

/** `objetId` : la demande pour une réparation. */
export interface Achat {
  nature: NatureAchat
  objetId: number
  date: string
  vehiculeId: number | null
  pour: string | null
  objet: string
  fournisseur: string | null
  numero: string | null
  montant: number | null
  factures: FichierJoint[]
}

export interface DocumentVehicule {
  id: number
  type: TypeDocument
  numero: string | null
  organisme: string | null
  dateDebut: string | null
  dateEcheance: string
  montant: number | null
  observations: string | null
  /** Absent tant que le serveur n'est pas à jour. */
  scans?: FichierJoint[]
  version: number
}

export interface Releve {
  id: number
  date: string
  kilometrage: number
  origine: string
  motif: string | null
  auteur: string | null
}

export interface Echeance {
  nature:
    | 'SIGNALEMENT'
    | 'INCIDENT'
    | 'ENTRETIEN_PREVU'
    | 'ENTRETIEN'
    | 'VIDANGE_INITIALE'
    | 'FREINS'
    | 'PNEUS'
    | 'BATTERIE'
    | 'REMPLACEMENT'
    | 'DOCUMENT'
    | 'RELEVE'
  objetId: number
  vehiculeId: number
  vehicule: string
  libelle: string
  date: string | null
  kilometrage: number | null
  kilometrageActuel: number
  etat: EtatEcheance
}

export type Operation = 'VIDANGE' | 'FREINS' | 'PNEUS' | 'BATTERIE'
export const LIBELLES_OPERATION: Record<Operation, string> = {
  VIDANGE: 'Vidange',
  FREINS: 'Freins',
  PNEUS: 'Pneus',
  BATTERIE: 'Batterie',
}
/** Fréquence d'un entretien : la première échéance atteinte compte. */
export interface Intervalle {
  operation: Operation
  kilometres: number | null
  mois: number | null
  /** Réglé pour ce véhicule, et non repris du parc. */
  propre: boolean
}

export type TypeSignalement = 'BRUIT' | 'VOYANT' | 'FUITE' | 'FREINS' | 'AUTRE'
export const LIBELLES_SIGNALEMENT: Record<TypeSignalement, string> = {
  VOYANT: 'Voyant allumé',
  BRUIT: 'Bruit anormal',
  FUITE: 'Fuite',
  FREINS: 'Freins',
  AUTRE: 'Autre problème',
}
export interface Signalement {
  id: number
  type: TypeSignalement
  description: string
  date: string
  auteur: string | null
  suite: string | null
  traiteLe: string | null
}

/** Permis de conduire d'un chauffeur. */
export interface Permis {
  id: number
  agentId: number
  agent: string
  numero: string
  categorie: string | null
  dateDelivrance: string | null
  dateExpiration: string
  observations: string | null
  etat: EtatEcheance
  version: number
}
export interface PermisDuParc {
  permis: Permis[]
  /** Conduisent ou ont un véhicule, sans permis enregistré. */
  manquants: { agentId: number; agent: string }[]
}

export type TypeIncident = 'ACCIDENT' | 'PANNE'
export const LIBELLES_INCIDENT: Record<TypeIncident, string> = { ACCIDENT: 'Accident', PANNE: 'Panne' }
export type AssuranceIncident = 'A_DECLARER' | 'DECLAREE' | 'SANS_OBJET'
export const LIBELLES_ASSURANCE: Record<AssuranceIncident, string> = {
  A_DECLARER: 'À déclarer',
  DECLAREE: 'Déclarée',
  SANS_OBJET: 'Pas de déclaration',
}
export interface Incident {
  id: number
  vehiculeId: number
  vehicule: string
  type: TypeIncident
  date: string
  lieu: string | null
  conducteurId: number | null
  /** Chauffeur saisi à la main ; `conducteur` est le nom à afficher. */
  conducteurNom: string | null
  conducteur: string | null
  circonstances: string
  degats: string | null
  tiers: string | null
  assurance: AssuranceIncident | null
  declareeLe: string | null
  referenceAssurance: string | null
  indemnite: number | null
  /** Frais autres que la réparation. */
  cout: number | null
  reparation: {
    id: number
    statut: Entretien['statut']
    dateDebut: string
    dateFin: string | null
    garage: string | null
    travaux: string
    cout: number | null
  } | null
  coutTotal: number | null
  suite: string | null
  closLe: string | null
  auteur: string | null
  photos: FichierJoint[]
  /** Dernière demande de réparation liée. */
  demande?: { id: number; statut: StatutReparation } | null
  version: number
}

/** En km par gallon ; écart en pour cent, négatif quand le véhicule consomme plus que d'habitude. */
export interface Consommation {
  habituelle: number
  recente: number
  ecart: number
  anormale: boolean
}

export const LIBELLES_ACQUISITION = { ACHAT: 'Achat', DON: 'Don', TRANSFERT: "Transfert d'une autre institution", DEJA_AU_PARC: 'Déjà au parc avant SIGA' }
export type ModeAcquisition = keyof typeof LIBELLES_ACQUISITION

export const LIBELLES_ETAT_RECEPTION = { NEUF: 'Neuf', BON: 'Bon', MOYEN: 'Moyen', MAUVAIS: 'Mauvais' }
export type EtatReception = keyof typeof LIBELLES_ETAT_RECEPTION

/** Arrivée d'un véhicule à l'ARCA ; `kilometrage` : compteur ce jour-là. */
export interface Reception {
  mode: ModeAcquisition | null
  date: string | null
  etat: EtatReception | null
  kilometrage: number | null
  recuParId: number | null
  recuPar: string | null
  fichiers: FichierJoint[]
  /** L'agent connecté peut ajouter et retirer des papiers. */
  modifiable: boolean
}

export interface FicheVehicule {
  /** Absents tant que le serveur n'est pas à jour. */
  horsService?: { date: string; motif: string; parLeDirecteur: boolean } | null
  changeStatut?: boolean
  id: number
  immatriculation: string
  type: TypeVehicule
  marque: string
  modele: string
  annee: number | null
  couleur: string | null
  numeroChassis: string | null
  numeroMoteur: string | null
  carburant: Carburant
  places: number | null
  kilometrage: number
  dateAcquisition: string | null
  fournisseur: string | null
  valeurAcquisition: number | null
  statut: StatutVehicule
  observations: string | null
  dateReforme: string | null
  decisionReforme: string | null
  motifReforme: string | null
  version: number
  modifiable: boolean
  affectation: Affectation | null
  affectations: Affectation[]
  missions: MissionVehicule[]
  entretiens: Entretien[]
  remplacements: Remplacement[]
  documents: DocumentVehicule[]
  releves: Releve[]
  echeances: Echeance[]
  /** Absents tant que le serveur n'est pas à jour. */
  intervalles?: Intervalle[]
  signalements?: Signalement[]
  photo?: FichierJoint | null
  reception?: Reception
  plaqueEnAttente?: boolean
}

export interface LigneDemande {
  id: number
  destination: string
  direction: string
  demandeur: string
  depart: string
  retour: string
  passagers: number
  statut: StatutDemande
  vehicule: string | null
  conducteur: string | null
}

export interface FicheDemande {
  demande: LigneDemande
  directionId: number
  motif: string
  avecChauffeur: boolean
  soumiseLe: string
  vehiculeId: number | null
  conducteurId: number | null
  kilometrageDepart: number | null
  kilometrageRetour: number | null
  retourEffectif: string | null
  probleme: string | null
  kilometrageVehicule: number | null
  etapes: { nature: string; auteur: string; date: string; commentaire: string | null }[]
  actions: {
    modifier: boolean
    annuler: boolean
    valider: boolean
    refuser: boolean
    attribuer: boolean
    /** Absent tant que le serveur n'est pas à jour. */
    controler?: boolean
    retour: boolean
  }
  version: number
}

export interface VehiculeChoix {
  id: number
  libelle: string
  places: number | null
  empechement: string | null
  avertissement: string | null
}

export interface AgentChoix {
  id: number
  matricule: string
  nomComplet: string
  direction: string | null
}

export interface MissionAccueil {
  demande: LigneDemande
  enCours: boolean
  enRetard: boolean
  aReattribuer: boolean
}

export interface MoisCarburant {
  mois: string
  gallons: number
  montant: number
}

export interface TableauVehicules {
  vehicules: number
  disponibles: number
  affectes: number
  enMission: number
  enEntretien: number
  horsService: number
  aValider: number
  aAttribuer: number
  aReattribuer: number
  echeancesDepassees: number
  echeancesProches: number
  compteursARelever: number
  echeances: Echeance[]
  missions: MissionAccueil[]
  fichesDuMois: number
  generatrices: MoisCarburant[]
  carburantVehicules?: MoisCarburant[]
  permisARenouveler?: number
  reparations?: number
  reparationsADecider?: number
  facturesManquantes?: number
}

export interface MesVehicules {
  missions: { demande: LigneDemande; controler?: boolean; retour: boolean; kilometrage: number; vehiculeId?: number }[]
  vehicules: { id: number; libelle: string; kilometrage: number; depuis: string; dernierReleve: string | null }[]
}

/** Bons remis pour un mois à une entité, à un agent ou à un membre du Conseil d'administration. */
export interface Dotation {
  id: number
  mois: string
  directionId: number | null
  agentId: number | null
  membreConseil: string | null
  beneficiaire: string
  nombreBons: number
  /** Vide pour les anciennes dotations, comptées sans valeurs. */
  coupures: Record<string, number>
  /** Numéros de série remis ; absents tant que le serveur n'est pas à jour. */
  numeros?: PlageBons[]
  /** Bons qui restent aujourd'hui à l'entité ; absent pour une personne. */
  solde: Record<string, number> | null
  dateRemise: string | null
  recuPar: string | null
  /** Remise faite, signature attendue ; absents tant que le serveur n'est pas à jour. */
  aSigner?: boolean
  signee?: boolean
  /** Celui qui a remis les bons doutait de la signature. */
  signatureAVerifier?: boolean
  /** L'agent connecté a reçu ces bons et peut le confirmer avec son compte. */
  peutConfirmer?: boolean
  observations: string | null
  version: number
}

/** Reçu signé d'une remise de bons. */
export interface RecuSigne extends RecuReception {
  bons: string
  montant: number
}

export interface VehiculeEntite {
  id: number
  libelle: string
  carburant: Carburant
  kilometrage: number
  /** Entités dont les bons peuvent servir pour ce véhicule. */
  entites: number[]
}

export interface MesBons {
  entites: { id: number; libelle: string; solde: Record<string, number> }[]
  vehicules: VehiculeEntite[]
  recus: Dotation[]
  donnes: Bon[]
  personnels: Dotation[]
  /** Bons reçus comme chauffeur, encore à signer. */
  aConfirmer?: Bon[]
}

export interface Generatrice {
  id: number
  numeroInventaire: string
  libelle: string
  reformee: boolean
}

/** Numéros de série qui se suivent, pour des bons d'une même valeur. */
export interface PlageBons {
  valeur: number
  premier: string
  dernier: string
  nombre: number
}

export interface BonSitue {
  id: number
  valeur: number
  numero: string
  etat: 'AU_STOCK' | 'REMIS' | 'DONNE' | 'PERDU'
  lieu: string
}

/** Stock de bons de la logistique ; seules les valeurs déjà achetées y figurent. */
export interface SituationBons {
  totaux: { valeur: number; achetes: number; auStock: number; remis: number; donnes: number; perdus: number }[]
  auStock: PlageBons[]
  detenteurs: { nom: string; plages: PlageBons[] }[]
  lots: (PlageBons & { id: number; dateAchat: string; fournisseur: string | null; facture: string | null; observations: string | null; auStock: number })[]
  perdus: BonSitue[]
}

export interface ControleBons {
  presents: number
  manquants: BonSitue[]
  inattendus: BonSitue[]
  inconnus: string[]
}

/** Carburants que l'on achète ; un véhicule hybride prend de la gazoline. */
export const CARBURANTS_POMPE = { DIESEL: 'Diesel', GAZOLINE: 'Gazoline' }
export type CarburantPompe = keyof typeof CARBURANTS_POMPE

/** Achat en gros ou contrôle de la réserve ; `gallons` est l'écart pour un contrôle. */
export interface MouvementReserve {
  id: number
  type: 'ACHAT' | 'CONTROLE'
  date: string
  carburant: CarburantPompe
  gallons: number
  montant: number
  /** Gallons mesurés, pour un contrôle. */
  mesure: number | null
  /** Contrôle : écarts additionnés sur 30 jours et écart accepté ce jour-là. */
  ecartCumule?: number | null
  ecartAccepte?: number | null
  anormal?: boolean
  fournisseur: string | null
  facture: string | null
  observations: string | null
  version: number
}

export interface SituationReserve {
  /** `ecarts` : écarts déjà trouvés sur 30 jours ; `accepte` : écart accepté aujourd'hui. */
  restes: { carburant: CarburantPompe; gallons: number; montant: number; ecarts?: number; accepte?: number }[]
  mouvements: MouvementReserve[]
}

export interface Bon {
  id: number
  numero: string
  /** Génératrice du Patrimoine, ou véhicule du parc. */
  bienId: number | null
  vehiculeId: number | null
  beneficiaire: string
  /** Entité dont les bons ont servi ; absente quand la logistique les remet elle-même. */
  directionId: number | null
  direction: string | null
  kilometrage: number | null
  date: string
  carburant: Carburant
  gallons: number | null
  montant: number
  /** Bons remis pour un véhicule : nombre par valeur en gourdes. */
  coupures: Record<string, number>
  /** Absents tant que le serveur n'est pas à jour. */
  numeros?: PlageBons[]
  /** Plein d'un véhicule payé à la station, sans bons. */
  achatDirect?: boolean
  /** Carburant pris dans la réserve. */
  deReserve?: boolean
  station: string | null
  retirePar: string | null
  /** Dossier RH du chauffeur ; vide pour une personne extérieure ou un ancien bon. */
  retireParId?: number | null
  /** Bons remis, signature attendue. */
  aSigner?: boolean
  signee?: boolean
  /** Celui qui a remis les bons doutait de la signature. */
  signatureAVerifier?: boolean
  peutConfirmer?: boolean
  observations: string | null
  annule: boolean
  motifAnnulation: string | null
  version: number
}

export interface PieceEntretien {
  id: number
  entretienId: number
  vehiculeId: number
  vehicule: string
  articleId: number
  article: string
  unite: string | null
  quantite: number
  quantiteServie: number
  statut: string
  motifRefus: string | null
  traiteeLe: string | null
}

export interface ParametresParc {
  serviceGestionnaireId: number | null
  serviceGestionnaire: string | null
  rappelKm: number
  rappelJours: number
  echeanceJours: number
  ecartConsommation?: number
  /** Absents tant que le serveur n'est pas à jour ; un montant vide veut dire « pas de limite fixée ». */
  limiteLogistique?: number | null
  limiteDab?: number | null
  /** Écart accepté dans la réserve : pour cent des gallons sortis en 30 jours, plus des gallons. */
  reservePourcent?: number
  reserveGallons?: number
  regleLimites?: boolean
  version: number
}

export interface Conso {
  bons: number
  gallons: number
  montant: number
  /** Bons dont les gallons manquent : le total en gallons ne les compte pas. */
  sansGallons: number
}

export type EtatService = 'AU_GARAGE' | 'SIGNALE' | 'DEPASSE' | 'PROCHE' | 'JAMAIS_FIXE'

export interface PapierVehicule {
  expiration: string
  etat: EtatEcheance
}

/** Dépenses d'un véhicule, en gourdes ; `rembourse` n'est pas déduit du total. */
export interface CoutVehicule {
  carburant: number
  entretien: number
  pieces: number
  assurance: number
  papiers: number
  accidents: number
  total: number
  rembourse: number
}

export interface RapportParc {
  /** Absentes tant que le serveur n'est pas à jour. */
  reparations?: {
    id: number
    date: string
    vehiculeId: number
    vehicule: string
    probleme: string
    demandeur: string
    statut: StatutReparation
    garage: string | null
    devis: number | null
    cout: number | null
  }[]
  /** Absents tant que le serveur n'est pas à jour. */
  papiers?: {
    vehiculeId: number
    vehicule: string
    assurance: PapierVehicule | null
    vignette: PapierVehicule | null
    plaque: PapierVehicule | null
    vitresTeintees: PapierVehicule | null
  }[]
  /** Absents tant que le serveur n'est pas à jour. */
  filtres?: { nom: string; valeur: string }[]
  /** directionId vide : véhicules sans affectation. */
  parDirection?: { directionId: number | null; libelle: string; vehicules: number; missions: number; carburant: Conso; cout: CoutVehicule }[]
  du: string
  au: string
  vehicules: Conso
  generatrices: Conso
  total: Conso
  parVehicule: { id: number; libelle: string; affectation: string | null; missions: number; kilometres: number; carburant: Conso; entretien: number; kmParGallon: number | null; consommation: Consommation | null; cout?: CoutVehicule }[]
  /** directionId vide : bons remis par la logistique elle-même. Reçu et reste vides quand le rapport ne retient que certains véhicules. */
  parEntite: { directionId: number | null; libelle: string; bonsRecus: number | null; montantRecu: number | null; donnes: Conso; reste: number | null }[]
  personnes: { nom: string; bonsRecus: number; montantRecu: number }[]
  parGeneratrice: { id: number; libelle: string; carburant: Conso }[]
  parMois: { mois: string; vehicules: Conso; generatrices: Conso; total: Conso }[]
  services: {
    vehiculeId: number
    vehicule: string
    besoin: string
    date: string | null
    kilometrage: number | null
    kilometrageActuel: number
    etat: EtatService
  }[]
  pieces: {
    date: string
    vehiculeId: number
    vehicule: string
    piece: string
    quantite: number
    kilometrage: number | null
    reference: string | null
    fournisseur: string | null
    duStock: boolean
    cout: number | null
  }[]
}

export type StatutReparation =
  | 'DEMANDEE'
  | 'A_VALIDER_DAB'
  | 'A_VALIDER_DG'
  | 'VALIDEE'
  | 'EN_REPARATION'
  | 'TERMINEE'
  | 'REFUSEE'
  | 'ANNULEE'
export const LIBELLES_REPARATION: Record<StatutReparation, string> = {
  DEMANDEE: 'À examiner par la logistique',
  A_VALIDER_DAB: 'À valider par le directeur administratif',
  A_VALIDER_DG: 'À valider par la Direction générale',
  VALIDEE: 'Accordée',
  EN_REPARATION: 'Au garage',
  TERMINEE: 'Terminée',
  REFUSEE: 'Refusée',
  ANNULEE: 'Annulée',
}
export const REPARATION_FINIE: StatutReparation[] = ['TERMINEE', 'REFUSEE', 'ANNULEE']

export type EtapeReparation =
  | 'DEMANDE'
  | 'MODIFICATION'
  | 'DEVIS'
  | 'ACCORD_LOGISTIQUE'
  | 'ACCORD_DAB'
  | 'ACCORD_DG'
  | 'RESERVE'
  | 'FIN_RESERVE'
  | 'REVISION'
  | 'REFUS'
  | 'ENTREE_GARAGE'
  | 'RETOUR'
  | 'ANNULATION'
export const LIBELLES_ETAPE_REPARATION: Record<EtapeReparation, string> = {
  DEMANDE: 'Demandée',
  MODIFICATION: 'Modifiée',
  DEVIS: 'Devis enregistré',
  ACCORD_LOGISTIQUE: 'Accordée par la logistique',
  ACCORD_DAB: 'Accordée par le directeur administratif',
  ACCORD_DG: 'Accordée par la Direction générale',
  RESERVE: 'Décision réservée au DG',
  FIN_RESERVE: 'Réserve du DG levée',
  REVISION: 'Décision du DGA revue',
  REFUS: 'Refusée',
  ENTREE_GARAGE: 'Entrée au garage',
  RETOUR: 'Retour du garage',
  ANNULATION: 'Annulée',
}

export interface LigneReparation {
  id: number
  vehicule: string
  date: string
  probleme: string
  demandeur: string
  statut: StatutReparation
  devis: number | null
  /** Attend une action de l'agent connecté. */
  aDecider: boolean
}

export interface FicheReparation {
  id: number
  vehiculeId: number
  vehicule: string
  statutVehicule: StatutVehicule
  kilometrage: number
  date: string
  probleme: string
  immobilise: boolean
  demandeur: string
  statut: StatutReparation
  garage: string | null
  travaux: string | null
  devis: number | null
  /** Le DG s'est réservé la décision. */
  reservee: boolean
  /** Décidée par le DGA, par délégation de signature du DG (décret du 17 mai 2005, art. 170). */
  signeeParDelegation: boolean
  auGarage: { entree: string; sortiePrevue: string | null; sortie: string | null; travaux: string; cout: number | null } | null
  photos: FichierJoint[]
  scansDevis: FichierJoint[]
  factures: FichierJoint[]
  etapes: { nature: EtapeReparation; auteur: string; date: string; commentaire: string | null }[]
  actions: {
    modifier: boolean
    annuler: boolean
    chiffrer: boolean
    valider: boolean
    refuser: boolean
    reserver: boolean
    leverReserve: boolean
    reviser: boolean
    demarrer: boolean
    terminer: boolean
    joindre: ('PHOTO' | 'DEVIS' | 'FACTURE')[]
    papier?: SignatairePapier | null
  }
  /** Décision signée sur papier par l'intérimaire extérieur du DG. */
  papier?: PapierSigne | null
  version: number
}
