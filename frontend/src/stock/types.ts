/** Types du module Stock, tels que renvoyés par l'API /api/stock. */

export interface PageVue<T> {
  elements: T[]
  total: number
  page: number
  pages: number
}

export interface CategorieVue {
  id: number
  code: string
  libelle: string
  actif: boolean
  version: number
}

export interface ArticleVue {
  id: number
  code: string
  libelle: string
  description: string | null
  categorie: CategorieVue
  unite: string
  seuilAlerte: number
  actif: boolean
  version: number
}

export interface MagasinVue {
  id: number
  code: string
  libelle: string
  directionId: number
  actif: boolean
  version: number
}

export interface LigneEtatVue {
  articleId: number
  code: string
  libelle: string
  categorie: string
  unite: string
  seuilAlerte: number
  quantite: number
  sousSeuil: boolean
}

export type TypeMouvement = 'ENTREE' | 'SORTIE' | 'AJUSTEMENT' | 'REPRISE'

export const LIBELLES_MOUVEMENT: Record<TypeMouvement, string> = {
  ENTREE: 'Entrée',
  SORTIE: 'Sortie',
  AJUSTEMENT: "Ajustement d'inventaire",
  REPRISE: 'Reprise initiale',
}

export interface MouvementVue {
  id: number
  date: string
  type: TypeMouvement
  articleId: number
  articleCode: string
  articleLibelle: string
  unite: string
  quantite: number
  quantiteApres: number
  prixUnitaire: number | null
  entreeId: number | null
  directionBeneficiaireId: number | null
  motif: string | null
  auteurId: number | null
}

export type StatutDemande =
  | 'SOUMISE'
  | 'VALIDEE_CHEF'
  | 'VALIDEE_DIRECTION'
  | 'VALIDEE'
  | 'PARTIELLEMENT_SERVIE'
  | 'SERVIE'
  | 'CLOTUREE'
  | 'REFUSEE'
  | 'ANNULEE'

export const LIBELLES_STATUT_DEMANDE: Record<StatutDemande, string> = {
  SOUMISE: 'Attend le chef de service',
  VALIDEE_CHEF: 'Attend le directeur',
  VALIDEE_DIRECTION: 'Attend la validation finale',
  VALIDEE: 'Validée, à servir',
  PARTIELLEMENT_SERVIE: 'Servie en partie',
  SERVIE: 'Servie',
  CLOTUREE: 'Close',
  REFUSEE: 'Refusée',
  ANNULEE: 'Annulée',
}

export const LIBELLES_ETAPE: Record<string, string> = {
  SOUMISSION: 'Demande soumise',
  VALIDATION_CHEF: 'Validée par le chef de service',
  VALIDATION_DIRECTEUR: 'Validée par le directeur',
  VALIDATION_FINALE: 'Validation finale (direction du magasin)',
  REFUS: 'Refusée',
  SERVICE: 'Fournitures servies',
  CLOTURE: 'Demande close',
  ANNULATION: 'Annulée par le demandeur',
}

export interface DemandeResume {
  id: number
  directionId: number
  direction: string
  demandeurId: number
  demandeur: string
  magasinId: number
  objet: string | null
  statut: StatutDemande
  soumiseLe: string
  nombreArticles: number
}

export interface LigneDemandeVue {
  id: number
  articleId: number
  code: string
  libelle: string
  unite: string
  quantiteDemandee: number
  quantiteServie: number
  reste: number
}

export interface EtapeVue {
  nature: string
  auteurId: number
  auteur: string
  date: string
  commentaire: string | null
}

export interface ActionsDemande {
  valider: boolean
  refuser: boolean
  servir: boolean
  cloturer: boolean
  annuler: boolean
}

export interface DemandeDetail {
  demande: DemandeResume
  magasin: string
  lignes: LigneDemandeVue[]
  etapes: EtapeVue[]
  actions: ActionsDemande
}

export type NatureInventaire = 'PERIODIQUE' | 'REPRISE'
export type StatutInventaire = 'EN_COURS' | 'VALIDE' | 'ABANDONNE'

export const LIBELLES_STATUT_INVENTAIRE: Record<StatutInventaire, string> = {
  EN_COURS: 'En cours',
  VALIDE: 'Validé',
  ABANDONNE: 'Abandonné',
}

export interface InventaireResume {
  id: number
  magasinId: number
  nature: NatureInventaire
  statut: StatutInventaire
  ouvertLe: string
  ouvertPar: number
  closLe: string | null
  closPar: number | null
  observations: string | null
  motifAbandon: string | null
}

export interface LigneInventaireVue {
  articleId: number
  code: string
  libelle: string
  unite: string
  quantiteTheorique: number
  quantiteComptee: number | null
  ecart: number
  justification: string | null
}

export interface InventaireDetail {
  inventaire: InventaireResume
  lignes: LigneInventaireVue[]
  comptees: number
  ecarts: number
}
