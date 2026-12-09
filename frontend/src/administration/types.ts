/** DG ; directions et unités (même rang) ; services ; sections. */
export type TypeDirection = 'DIRECTION_GENERALE' | 'DIRECTION' | 'UNITE' | 'SERVICE' | 'SECTION'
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
  DIRECTION_GENERALE: 'Direction générale',
  DIRECTION: 'Direction',
  UNITE: 'Unité',
  SERVICE: 'Service',
  SECTION: 'Section',
}

export const LIBELLES_NOUVEAU: Record<TypeDirection, string> = {
  DIRECTION_GENERALE: 'Nouvelle direction générale',
  DIRECTION: 'Nouvelle direction',
  UNITE: 'Nouvelle unité',
  SERVICE: 'Nouveau service',
  SECTION: 'Nouvelle section',
}

/** Ce qu'on peut rattacher à chaque niveau. */
export const TYPES_ENFANTS: Record<TypeDirection, TypeDirection[]> = {
  DIRECTION_GENERALE: ['DIRECTION', 'UNITE'],
  DIRECTION: ['SERVICE'],
  UNITE: ['SERVICE'],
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
