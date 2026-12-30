import type { SignatairePapier, PapierSigne, TitreDecision } from './decisionPapier.ts'

export type EtatPlan = 'PREPARATION' | 'SOUMIS' | 'APPROUVE'
export type EtatFormation = 'PROPOSEE' | 'RETENUE' | 'ECARTEE' | 'APPROUVEE' | 'REALISEE' | 'ANNULEE'

export interface ExercicePlan {
  exercice: number
  libelle: string
  courant: boolean
}

export interface AgentFormation {
  id: number
  nom: string
  matricule: string
  poste: string | null
  direction: string
  /** Entré en service il y a moins de deux ans (décret du 17 mai 2005, art. 115). */
  recent: boolean
  present: boolean | null
}

export interface FormationPrevue {
  id: number
  directionId: number
  direction: string
  intitule: string
  objectif: string
  nature: 'FORMATION' | 'PERFECTIONNEMENT'
  etranger: boolean
  organisme: string | null
  lieu: string | null
  trimestre: number
  dateDebut: string | null
  dateFin: string | null
  nombre: number
  cout: number | null
  etat: EtatFormation
  proposeePar: string
  proposeeLe: string
  motif: string | null
  participants: AgentFormation[]
  actions: {
    modifier: boolean
    supprimer: boolean
    retenir: boolean
    ecarter: boolean
    organiser: boolean
    realiser: boolean
    annuler: boolean
  }
  version: number
}

export interface PlanFormation {
  exercice: number
  libelle: string
  debut: string
  fin: string
  etat: EtatPlan
  soumisPar: string | null
  soumisLe: string | null
  reservePar: string | null
  decidePar: string | null
  decideLe: string | null
  decideA: TitreDecision | null
  /** Décision signée sur papier par l'intérimaire extérieur du DG. */
  papier?: PapierSigne | null
  motifRenvoi: string | null
  omrhLe: string | null
  omrhReference: string | null
  formations: FormationPrevue[]
  actions: {
    proposer: boolean
    soumettre: boolean
    decider: boolean
    reserver: boolean
    leverReserve: boolean
    reviser: boolean
    transmettre: boolean
    papier?: SignatairePapier | null
  }
  version: number | null
}

export interface BesoinReleve {
  agentId: number
  agent: string
  directionId: number
  besoin: string
  origine: string
}

export interface FormationAVenir {
  id: number
  intitule: string
  organisme: string | null
  lieu: string | null
  exercice: string
  trimestre: number
  dateDebut: string | null
  dateFin: string | null
}

export const LIBELLES_ETAT_FORMATION: Record<EtatFormation, string> = {
  PROPOSEE: 'À étudier par la RH',
  RETENUE: 'Retenue par la RH',
  ECARTEE: 'Écartée',
  APPROUVEE: 'Approuvée',
  REALISEE: 'Réalisée',
  ANNULEE: 'Annulée',
}

export const LIBELLES_ETAT_PLAN: Record<EtatPlan, string> = {
  PREPARATION: 'En préparation',
  SOUMIS: 'À approuver par la Direction générale',
  APPROUVE: 'Approuvé',
}

/** Trimestres de l'exercice fiscal, du 1er octobre au 30 septembre. */
export const TRIMESTRES = ['octobre à décembre', 'janvier à mars', 'avril à juin', 'juillet à septembre']

/** « d'avril à juin », « de janvier à mars ». */
export const periode = (n: number) => (/^[ao]/.test(TRIMESTRES[n - 1]) ? "d'" : 'de ') + TRIMESTRES[n - 1]

/** Formations qui comptent dans le plan : ni simples propositions, ni écartées, ni annulées. */
export const auPlan = (f: FormationPrevue) => f.etat === 'RETENUE' || f.etat === 'APPROUVEE' || f.etat === 'REALISEE'

export const ecartee = (f: FormationPrevue) => f.etat === 'ECARTEE' || f.etat === 'ANNULEE'

/** Coût total et nombre d'agents des formations du plan. */
export function totauxPlan(formations: FormationPrevue[]) {
  const retenues = formations.filter(auPlan)
  return {
    nombre: retenues.length,
    agents: retenues.reduce((n, f) => n + f.nombre, 0),
    cout: retenues.reduce((n, f) => n + (f.cout ?? 0), 0),
    sansCout: retenues.filter((f) => f.cout === null).length,
  }
}

/** Organisme, lieu et dates d'une formation. */
export interface Organisation {
  organisme: string
  lieu: string
  dateDebut: string
  dateFin: string
}

export const organisationDe = (f: FormationPrevue | null): Organisation => ({
  organisme: f?.organisme ?? '',
  lieu: f?.lieu ?? '',
  dateDebut: f?.dateDebut ?? '',
  dateFin: f?.dateFin ?? '',
})

export const corpsOrganisation = (o: Organisation) => ({
  organisme: o.organisme.trim() || null,
  lieu: o.lieu.trim() || null,
  dateDebut: o.dateDebut || null,
  dateFin: o.dateFin || null,
})
