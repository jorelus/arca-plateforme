import type { SignatairePapier, PapierSigne, TitreDecision } from './decisionPapier.ts'

/** Agent en poste ; la date et la raison d'une libération ne sont données que selon les droits. */
export interface OccupantPoste {
  agentId: number | null
  nom: string
  bientotLibre: boolean
  libreLe: string | null
  raison: 'DEPART' | 'RETRAITE' | null
}

/** Ligne du tableau ; sans `id`, le poste est inscrit dans des dossiers sans être prévu. */
export interface LignePoste {
  id: number | null
  directionId: number
  direction: string
  intitule: string
  autresIntitules: string[]
  categorie: string | null
  profil: string | null
  prevus: number
  occupes: number
  vacants: number
  bientotLibres: number
  /** Demandes en cours sur ce poste. */
  demandes: number
  occupants: OccupantPoste[]
  version: number | null
}

export interface TableauPostes {
  lignes: LignePoste[]
  sansPoste: { agentId: number; nom: string }[]
}

export interface PosteVacant {
  direction: string
  intitule: string
  categorie: string | null
  profil: string | null
  vacants: number
}

export type EtatDemandePoste = 'DEMANDEE' | 'VERIFIEE' | 'ACCORDEE' | 'REFUSEE' | 'POURVUE'
export type Recrutement = 'INTERNE' | 'EXTERNE'

export interface DemandePoste {
  id: number
  directionId: number
  direction: string
  nature: 'POURVOIR' | 'CREER'
  postePrevuId: number | null
  intitule: string
  nombre: number
  motif: string
  profil: string
  etat: EtatDemandePoste
  demandeePar: string
  demandeeLe: string
  verifieePar: string | null
  verifieeLe: string | null
  recrutement: Recrutement | null
  budgetPrevu: boolean | null
  avisRh: string | null
  reserveePar: string | null
  decidePar: string | null
  decideLe: string | null
  decideA: TitreDecision | null
  /** Décision signée sur papier par l'intérimaire extérieur du DG. */
  papier?: PapierSigne | null
  motifRefus: string | null
  motifRevision: string | null
  omrhLe: string | null
  omrhReference: string | null
  pourvueLe: string | null
  retenus: string[]
  actions: {
    modifier: boolean
    verifier: boolean
    decider: boolean
    reserver: boolean
    leverReserve: boolean
    reviser: boolean
    transmettre: boolean
    pourvoir: boolean
    papier?: SignatairePapier | null
  }
  version: number
}

export const LIBELLES_ETAT_DEMANDE: Record<EtatDemandePoste, string> = {
  DEMANDEE: 'À vérifier par la RH',
  VERIFIEE: 'À décider par la Direction générale',
  ACCORDEE: 'Accordée, à pourvoir',
  REFUSEE: 'Refusée',
  POURVUE: 'Pourvue',
}

export const LIBELLES_CATEGORIE: Record<string, string> = {
  A: 'A : conception et direction',
  B: 'B : application',
  C: 'C : exécution',
  D: 'D',
}

export const enCours = (d: DemandePoste) => d.etat !== 'REFUSEE' && d.etat !== 'POURVUE'

export const places = (n: number) => `${n} place${n > 1 ? 's' : ''}`

/** Totaux d'un ensemble de lignes. */
export function totaux(lignes: LignePoste[]) {
  const somme = (cle: 'prevus' | 'occupes' | 'vacants' | 'bientotLibres') => lignes.reduce((n, l) => n + l[cle], 0)
  return { prevus: somme('prevus'), occupes: somme('occupes'), vacants: somme('vacants'), bientotLibres: somme('bientotLibres') }
}
