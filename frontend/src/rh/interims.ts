/** Intérim d'un responsable en congé, tel que le serveur le donne. */
export type EtatInterim = 'DESIGNE' | 'ACTIF' | 'SANS_INTERIM' | 'TERMINE'

export interface RoleATransmettre {
  attributionId: number
  libelle: string
  portee: string
  dejaDetenu: boolean
}

export interface InterimVue {
  demandeId: number
  absent: string
  fonction: string | null
  entites: string[]
  du: string
  /** Veille de la reprise. */
  au: string
  reprise: string
  /** Remplaçant proposé par le responsable avec sa demande. */
  propose: string | null
  /** Vide : personne n'est encore désigné. */
  etat: EtatInterim | null
  remplacant: string | null
  motif: string | null
  decidePar: string | null
  decideLe: string | null
  roles: RoleATransmettre[]
  peutDesigner: boolean
  peutActiver: boolean
  peutTerminer: boolean
}

export interface CandidatInterim {
  utilisateurId: number
  nom: string
  detail: string
  memeRang: boolean
  /** Choisi par le responsable absent. */
  propose: boolean
  empechement: string | null
}

/** Qui l'agent connecté peut proposer pendant son congé. */
export interface RemplacantsPossibles {
  responsable: boolean
  candidats: CandidatInterim[]
}

export const LIBELLES_ETAT_INTERIM: Record<EtatInterim | 'A_DESIGNER', string> = {
  A_DESIGNER: 'À désigner',
  DESIGNE: 'Accès à ouvrir',
  ACTIF: 'Organisé',
  SANS_INTERIM: "Pas d'intérim",
  TERMINE: 'Arrêté',
}
