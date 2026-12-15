/** Conseil d'administration (racine) ; DG ; directions et unités (même rang) ; services ; sections. */
export type TypeDirection = 'CONSEIL_ADMINISTRATION' | 'DIRECTION_GENERALE' | 'DIRECTION' | 'UNITE' | 'CELLULE' | 'SERVICE' | 'SECTION'

/** Entités fixées à l'installation : ni créées, ni retirées, ni déplacées. */
export function estFixe(type: TypeDirection): boolean {
  return type === 'CONSEIL_ADMINISTRATION' || type === 'DIRECTION_GENERALE'
}

/** Les membres du Conseil d'administration n'ont pas de compte (D-55) : ni agent ni rôle ne s'y rattache. */
export function accueilleDesComptes(type: TypeDirection): boolean {
  return type !== 'CONSEIL_ADMINISTRATION'
}
export type Departement =
  | 'ARTIBONITE'
  | 'CENTRE'
  | 'GRANDE_ANSE'
  | 'NIPPES'
  | 'NORD'
  | 'NORD_EST'
  | 'NORD_OUEST'
  | 'OUEST'
  | 'SUD'
  | 'SUD_EST'

/** Les dix départements d'Haïti, pour une entité implantée hors du siège. */
export const LIBELLES_DEPARTEMENT: Record<Departement, string> = {
  ARTIBONITE: 'Artibonite',
  CENTRE: 'Centre',
  GRANDE_ANSE: "Grand'Anse",
  NIPPES: 'Nippes',
  NORD: 'Nord',
  NORD_EST: 'Nord-Est',
  NORD_OUEST: 'Nord-Ouest',
  OUEST: 'Ouest',
  SUD: 'Sud',
  SUD_EST: 'Sud-Est',
}

export type Statut = 'ACTIF' | 'SUSPENDU' | 'DESACTIVE'

export interface DirectionVue {
  id: number
  code: string
  libelle: string
  sigle: string | null
  type: TypeDirection
  parentId: number | null
  responsableId: number | null
  /** Directeur, Coordonnateur, Chef de service… selon le niveau. */
  titreResponsable: string
  /** Directeur général adjoint : seulement à la Direction générale. */
  adjointId?: number | null
  titreAdjoint?: string | null
  /** Vide : même implantation que l'entité de rattachement. */
  departement: Departement | null
  localite: string | null
  actif: boolean
  dateDebut: string
  dateFin: string | null
  version: number
}

export interface PermissionVue {
  id: number
  code: string
  module: string
  libelle: string
  sensible: boolean
}

export interface RoleVue {
  id: number
  code: string
  libelle: string
  description: string | null
  module: string
  systeme: boolean
  exige2fa: boolean
  actif: boolean
  permissions: PermissionVue[]
  version: number
}

export interface UtilisateurVue {
  id: number
  identifiant: string
  sourceAuth: 'LOCAL' | 'AD'
  nom: string
  prenom: string
  courriel: string | null
  telephone: string | null
  fonction: string | null
  directionId: number | null
  directionLibelle: string | null
  statut: Statut
  doitChangerMotDePasse: boolean
  verrouille: boolean
  doubleAuthentification: boolean
  derniereConnexion: string | null
  version: number
  /** Matricule du dossier du personnel qui tient la fiche (nom, fonction, rattachement…), s'il y en a un. */
  dossierPersonnel?: string | null
}

export interface AttributionVue {
  id: number
  roleId: number
  roleCode: string
  roleLibelle: string
  directionId: number | null
  directionLibelle: string | null
  inclutSousDirections: boolean
  dateDebut: string
  dateFin: string | null
  motif: string | null
  retiree: boolean
}

export interface PageVue<T> {
  elements: T[]
  total: number
  page: number
  pages: number
}

export const LIBELLES_TYPE: Record<TypeDirection, string> = {
  CONSEIL_ADMINISTRATION: "Conseil d'administration",
  DIRECTION_GENERALE: 'Direction générale',
  DIRECTION: 'Direction',
  UNITE: 'Unité',
  CELLULE: 'Cellule',
  SERVICE: 'Service',
  SECTION: 'Section',
}

export const LIBELLES_NOUVEAU: Record<TypeDirection, string> = {
  CONSEIL_ADMINISTRATION: "Nouveau conseil d'administration",
  DIRECTION_GENERALE: 'Nouvelle direction générale',
  DIRECTION: 'Nouvelle direction',
  UNITE: 'Nouvelle unité',
  CELLULE: 'Nouvelle cellule',
  SERVICE: 'Nouveau service',
  SECTION: 'Nouvelle section',
}

/** Ce qu'on peut rattacher à chaque niveau. */
export const TYPES_ENFANTS: Record<TypeDirection, TypeDirection[]> = {
  CONSEIL_ADMINISTRATION: [],  // la DG y est rattachée une fois pour toutes
  DIRECTION_GENERALE: ['DIRECTION', 'UNITE', 'CELLULE'],
  DIRECTION: ['SERVICE'],
  UNITE: ['SERVICE'],
  CELLULE: ['SERVICE'],
  SERVICE: ['SECTION'],
  SECTION: [],
}

/** Niveaux auxquels une entité de ce type se rattache. */
export function typesParents(type: TypeDirection): TypeDirection[] {
  return (Object.keys(TYPES_ENFANTS) as TypeDirection[]).filter((t) => TYPES_ENFANTS[t].includes(type))
}

export const LIBELLES_STATUT: Record<Statut, string> = {
  ACTIF: 'Actif',
  SUSPENDU: 'Suspendu',
  DESACTIVE: 'Désactivé',
}

/** Ligne du journal d'audit (SOC-10). */
export interface LigneJournal {
  id: number
  horodatage: string
  utilisateurId: number | null
  identifiant: string | null
  adresseIp: string | null
  module: string
  action: string
  entiteType: string | null
  entiteId: string | null
  resume: string
  valeursAvant: string | null
  valeursApres: string | null
  resultat: 'SUCCES' | 'ECHEC'
}

/** Libellés des actions du journal d'audit. */
export const LIBELLES_ACTION: Record<string, string> = {
  CONNEXION: 'Connexion',
  ECHEC_CONNEXION: 'Échec de connexion',
  DECONNEXION: 'Déconnexion',
  CREATION: 'Création',
  MODIFICATION: 'Modification',
  DESACTIVATION: 'Désactivation',
  ATTRIBUTION_ROLE: 'Attribution de rôle',
  RETRAIT_ROLE: 'Retrait de rôle',
  CONSULTATION_SENSIBLE: 'Consultation sensible',
  EXPORT: 'Export',
  IMPRESSION: 'Impression',
  REIMPRESSION: 'Réimpression',
  ANNULATION: 'Annulation',
  DEBUT_APERCU: 'Début d\'aperçu (voir comme)',
  FIN_APERCU: 'Fin d\'aperçu (voir comme)',
}
