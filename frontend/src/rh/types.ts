import type { Chevauchement } from './chevauchement.ts'
import type { SignatairePapier, PapierSigne, TitreDecision } from './decisionPapier.ts'
export type StatutEmploi = 'FONCTIONNAIRE' | 'CONTRACTUEL' | 'STAGIAIRE' | 'CONSULTANT' | 'AUTRE'
export type StatutAgent = 'ACTIF' | 'DEPART_EN_COURS' | 'SORTI'
export type MotifDepart = 'DEMISSION' | 'RETRAITE' | 'INCAPACITE' | 'FIN_CONTRAT' | 'REVOCATION' | 'DECES' | 'MUTATION_EXTERNE' | 'AUTRE'
export type CategoriePiece =
  | 'IDENTITE'
  | 'CARTE_FISCALE'
  | 'ACTE_NAISSANCE'
  | 'ACTE_MARIAGE'
  | 'DIPLOME'
  | 'CV'
  | 'CONTRAT'
  | 'NOMINATION'
  | 'AFFECTATION'
  | 'EVALUATION'
  | 'FORMATION'
  | 'ATTESTATION'
  | 'CORRESPONDANCE'
  | 'DISCIPLINE'
  | 'MEDICAL'
  | 'CONGE'
  | 'AUTRE'
export type StatutConge = 'EN_COURS' | 'ACCORDEE' | 'REFUSEE' | 'ANNULEE'
export type Avis = 'FAVORABLE' | 'DEFAVORABLE'
export type NatureEtape = 'AVIS' | 'CONTROLE' | 'DECISION'
export type StatutPresence =
  | 'PRESENT'
  | 'RETARD'
  | 'ABSENCE_JUSTIFIEE'
  | 'ABSENCE_NON_JUSTIFIEE'
  | 'MISSION'
  | 'FORMATION'

export const LIBELLES_STATUT_EMPLOI: Record<StatutEmploi, string> = {
  FONCTIONNAIRE: 'Fonctionnaire',
  CONTRACTUEL: 'Contractuel',
  STAGIAIRE: 'Stagiaire',
  CONSULTANT: 'Consultant',
  AUTRE: 'Autre',
}
export type NiveauEtude = 'FONDAMENTAL' | 'SECONDAIRE' | 'TECHNIQUE' | 'LICENCE' | 'MASTER' | 'DOCTORAT'
export type Periodicite = 'MENSUELLE' | 'ANNUELLE' | 'PONCTUELLE'
export const LIBELLES_PERIODICITE: Record<Periodicite, string> = {
  MENSUELLE: 'Chaque mois',
  ANNUELLE: 'Chaque année',
  PONCTUELLE: 'Une seule fois',
}
/** Prime d'un agent, en gourdes. */
export interface Prime {
  libelle: string
  montant: number
  periodicite: Periodicite
}
export type EtatCivil = 'CELIBATAIRE' | 'MARIE' | 'PLACE' | 'DIVORCE' | 'VEUF'
export const LIBELLES_ETAT_CIVIL: Record<EtatCivil, string> = {
  CELIBATAIRE: 'Célibataire',
  MARIE: 'Marié(e)',
  PLACE: 'Placé(e), union libre',
  DIVORCE: 'Divorcé(e)',
  VEUF: 'Veuf ou veuve',
}
/** Commune d'Haïti (lieu de naissance). */
export interface CommuneVue {
  id: number
  departement: string
  departementLibelle: string
  arrondissement: string
  libelle: string
}
export interface Referentiels {
  communes: CommuneVue[]
  banques: { code: string; libelle: string }[]
}
export const LIBELLES_NIVEAU_ETUDE: Record<NiveauEtude, string> = {
  FONDAMENTAL: 'Fondamental',
  SECONDAIRE: 'Secondaire (baccalauréat)',
  TECHNIQUE: 'Technique ou professionnel',
  LICENCE: 'Licence',
  MASTER: 'Master ou maîtrise',
  DOCTORAT: 'Doctorat',
}
export const LIBELLES_STATUT_AGENT: Record<StatutAgent, string> = {
  ACTIF: 'En activité',
  DEPART_EN_COURS: 'Départ en cours',
  SORTI: 'Sorti',
}
export const LIBELLES_MOTIF_DEPART: Record<MotifDepart, string> = {
  DEMISSION: 'Démission',
  RETRAITE: 'Retraite',
  INCAPACITE: 'Incapacité permanente',
  FIN_CONTRAT: 'Fin de contrat',
  REVOCATION: 'Révocation',
  DECES: 'Décès',
  MUTATION_EXTERNE: 'Mutation hors ARCA',
  AUTRE: 'Autre',
}
export const LIBELLES_CATEGORIE_PIECE: Record<CategoriePiece, string> = {
  IDENTITE: "Carte d'identité (CIN) ou passeport",
  CARTE_FISCALE: "Carte d'identité fiscale (NIF)",
  ACTE_NAISSANCE: 'Acte ou extrait de naissance',
  ACTE_MARIAGE: 'Acte ou extrait de mariage',
  DIPLOME: 'Diplôme ou relevé de notes',
  CV: 'Curriculum vitae',
  CONTRAT: 'Contrat',
  NOMINATION: 'Nomination ou promotion',
  AFFECTATION: 'Affectation ou mutation',
  EVALUATION: 'Évaluation',
  FORMATION: 'Formation (attestation, certificat)',
  ATTESTATION: 'Attestation de travail ou de service',
  CORRESPONDANCE: 'Lettre ou courrier',
  DISCIPLINE: 'Avertissement ou sanction',
  MEDICAL: 'Certificat médical',
  CONGE: 'Congé',
  AUTRE: 'Autre',
}
export const LIBELLES_STATUT_CONGE: Record<StatutConge, string> = {
  EN_COURS: 'En cours',
  ACCORDEE: 'Accordé',
  REFUSEE: 'Refusé',
  ANNULEE: 'Annulé',
}
export const LIBELLES_PRESENCE: Record<StatutPresence, string> = {
  PRESENT: 'Présent',
  RETARD: 'En retard',
  ABSENCE_JUSTIFIEE: 'Absence justifiée',
  ABSENCE_NON_JUSTIFIEE: 'Absence non justifiée',
  MISSION: 'En mission',
  FORMATION: 'En formation',
}
export const LIBELLES_HISTORIQUE: Record<string, string> = {
  SOUMISSION: 'Demande',
  MODIFICATION: 'Modification par le demandeur',
  AVIS: 'Avis',
  CONTROLE: 'Contrôle DRH',
  DECISION: 'Décision',
  ETAPE_PASSEE: 'Étape passée',
  ANNULATION: 'Annulation ou suppression',
  RESERVATION: 'Réserve du DG',
  REVISION: 'Révision par la Direction générale',
}

/** Un congé accordé, ou une demande encore en circuit. */
export interface Absence {
  demandeId: number
  agentId: number
  agent: string
  directionId: number
  type: string
  du: string
  au: string
  accordee: boolean
}

export interface Absences {
  du: string
  au: string
  effectif: number
  joursNonOuvrables: string[]
  absences: Absence[]
}

export interface EntiteVue {
  id: number
  code: string
  libelle: string
  type: string
  parentId: number | null
}

export interface PageVue<T> {
  elements: T[]
  total: number
  page: number
  pages: number
}

export interface AgentResume {
  id: number
  matricule: string
  nom: string
  prenom: string
  poste: string | null
  directionId: number
  direction: string | null
  statutEmploi: StatutEmploi
  statut: StatutAgent
  aUnCompte: boolean
}

export interface AgentDetail {
  id: number
  matricule: string
  nom: string
  prenom: string
  sexe: string | null
  dateNaissance: string | null
  lieuNaissance: string | null
  communeNaissance: CommuneVue | null
  nif: string | null
  ninu: string | null
  etatCivil: EtatCivil | null
  telephone: string | null
  courriel: string | null
  adresse: string | null
  personneAPrevenir: string | null
  telephoneUrgence: string | null
  poste: string | null
  directionId: number
  direction: string | null
  statutEmploi: StatutEmploi
  dateEntree: string
  statut: StatutAgent
  dateDepart: string | null
  motifDepart: MotifDepart | null
  observationsDepart: string | null
  departClotureLe: string | null
  utilisateurId: number | null
  compte: string | null
  niveauEtude: NiveauEtude | null
  diplome: string | null
  congeAnnuelContrat: number | null
  dateContrat: string | null
  dateFinContrat?: string | null
  banqueCode: string | null
  banque: string | null
  numeroCompte: string | null
  modePaiement?: ModePaiement | null
  /** Montants en gourdes ; ceux du salaire et de la carte sont mensuels. */
  salaireMensuel?: number | null
  carteNumero?: string | null
  carteBanqueCode?: string | null
  carteBanque?: string | null
  carteMontant?: number | null
  primes?: Prime[]
  photoVersion: number | null
  version: number
}

export type ModePaiement = 'CHEQUE' | 'VIREMENT'

export const LIBELLES_MODE_PAIEMENT: Record<ModePaiement, string> = {
  CHEQUE: 'Chèque',
  VIREMENT: 'Virement bancaire',
}

export interface PeriodeVue {
  id: number
  statutEmploi: StatutEmploi
  dateDebut: string
  dateFin: string | null
  poste: string | null
  directionId: number | null
  direction: string | null
  acte: string | null
  observations: string | null
  version: number
}

export interface DossierVue {
  agent: AgentDetail
  periodes: PeriodeVue[]
  anciennete: Anciennete
  modifiable: boolean
  /** Vrai quand un administrateur voit la plateforme comme un autre agent. */
  remunerationMasquee?: boolean
}

export interface Anciennete {
  annees: number
  mois: number
}

export interface CompteVue {
  id: number
  identifiant: string
  nomComplet: string
  direction: string | null
}

export interface Bien {
  module: string
  reference: string
  libelle: string
}

export interface FerieVue {
  id: number
  date: string
  libelle: string
}

export interface EtapeVue {
  id: number
  ordre: number
  code: string
  libelle: string
  nature: NatureEtape
  portee: 'SERVICE' | 'DIRECTION' | 'ARCA'
  actif: boolean
}

export interface AgentCourt {
  id: number
  matricule: string
  nomComplet: string
  avecCompte?: boolean
}

export interface PieceVue {
  id: number
  categorie: CategoriePiece
  libelle: string
  nomFichier: string
  typeMime: string
  taille: number
  ajouteeLe: string
  dateDocument: string | null
  reference: string | null
}

export interface Solde {
  typeId: number
  type: string
  exercice: number
  libelleExercice: string
  acquis: number
  report: number
  pris: number
  enAttente: number
  restant: number
  /** Années de service au début de l'exercice (art. 110). */
  anneesService: number
  /** Jour où les jours de l'exercice deviennent utilisables ; avant, seul le report l'est. */
  ouverture: string
  /** Jours pris avant SIGA (reprise des soldes), compris dans `pris`. */
  prisHorsSiga?: number
}

export interface TypeConge {
  id: number
  code: string
  libelle: string
  decompteSolde: boolean
  joursParExercice: number | null
  justificatifRequis: boolean
  actif: boolean
  imputeSur: string | null
  plafondJours: number | null
  plafondParExercice: boolean
}

export interface DroitVue {
  id: number
  typeId: number
  statutEmploi: StatutEmploi
  anneesMin: number
  jours: number
}

export interface DemandeResume {
  id: number
  agentId: number
  agent: string
  matricule: string
  poste: string | null
  direction: string
  typeId: number
  type: string
  dateDebut: string
  dateFin: string
  dateReprise: string
  joursOuvrables: number
  exercice: string
  statut: StatutConge
  etapeEnAttente: string | null
  pourLeCompte: boolean
  /** Présent si le congé chevauche deux exercices. */
  chevauchement?: Chevauchement | null
  soumiseLe: string
}

export interface DemandeDetail {
  demande: DemandeResume
  motif: string | null
  derogation: string | null
  pieceJointeId: number | null
  saisiePar: string
  historique: {
    etapeCode: string | null
    etape: string | null
    nature: string
    avis: Avis | null
    auteur: string
    date: string
    commentaire: string | null
    signataire?: string | null
    codeVerification?: string | null
  }[]
  solde: Solde | null
  actions: {
    traiter: NatureEtape | null
    annuler: boolean
    modifier: boolean
    corriger: boolean
    reserver?: boolean
    leverReserve?: boolean
    reviser?: boolean
    retablir?: boolean
    /** Intérimaire extérieur du DG dont on peut enregistrer la décision signée sur papier. */
    papier?: SignatairePapier | null
  }
  /** Nom du DG qui s'est réservé la décision (file commune DG/DGA). */
  reserveePar?: string | null
  /** Titre de la décision finale. */
  decisionTitre?: TitreDecision | null
  /** Décision signée sur papier par l'intérimaire extérieur du DG. */
  papier?: PapierSigne | null
  /** Remplaçant proposé, si l'agent est un responsable ; `modifiable` : la personne connectée peut encore le choisir ;
   * `accordDesigne` : son accord sur le congé désigne le remplaçant. */
  interim?: { remplacantId: number | null; remplacant: string | null; modifiable: boolean; accordDesigne: boolean } | null
}

/** Le DG informe de son congé, personne ne l'accorde : seule cette étape passée n'a pas de code dans l'historique. */
export const informationDuDg = (d: DemandeDetail) => d.historique.some((h) => h.nature === 'ETAPE_PASSEE' && !h.etapeCode)

/** Feuille de congé imprimable (GET /api/rh/conges/{id}/feuille). */
export interface FeuilleConge {
  detail: DemandeDetail
  codeType: string
  statutEmploi: StatutEmploi
  dateEntree: string | null
  carriere: { statutEmploi: StatutEmploi; debut: string; fin: string | null }[]
  anciennete: { annees: number; mois: number }
  etapes: { id: number; ordre: number; code: string; libelle: string; nature: NatureEtape; actif: boolean }[]
}

export interface Simulation {
  joursOuvrables: number
  dateReprise: string
  exercice: number
  libelleExercice: string
  solde: Solde | null
  chevauchement?: Chevauchement | null
}

export interface PresenceVue {
  id: number
  date: string
  statut: StatutPresence
  heureArrivee: string | null
  heureDepart: string | null
  motif: string | null
  source: 'SAISIE' | 'POINTEUSE'
}

export interface LignePresence {
  agentId: number
  matricule: string
  nom: string
  prenom: string
  directionId: number
  presence: PresenceVue | null
  conge: string | null
}

export interface RecapPresence {
  agentId: number
  matricule: string
  nom: string
  prenom: string
  jours: Record<StatutPresence, number>
  joursConge: number
  joursOuvrables: number
  nonRenseignes: number
}
