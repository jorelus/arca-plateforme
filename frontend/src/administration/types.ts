export type TypeDirection = 'DIRECTION_GENERALE' | 'DIRECTION' | 'SERVICE' | 'UNITE'
export type Statut = 'ACTIF' | 'SUSPENDU' | 'DESACTIVE'

export interface DirectionVue {
  id: number
  code: string
  libelle: string
  sigle: string | null
  type: TypeDirection
  parentId: number | null
  responsableId: number | null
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
  SERVICE: 'Service',
  UNITE: 'Unité',
}

export const TYPE_ENFANT: Record<TypeDirection, TypeDirection | null> = {
  DIRECTION_GENERALE: 'DIRECTION',
  DIRECTION: 'SERVICE',
  SERVICE: 'UNITE',
  UNITE: null,
}

export const LIBELLES_STATUT: Record<Statut, string> = {
  ACTIF: 'Actif',
  SUSPENDU: 'Suspendu',
  DESACTIVE: 'Désactivé',
}
