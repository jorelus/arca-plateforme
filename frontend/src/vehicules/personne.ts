import { texte } from './formats.ts'

/** Un agent de l'ARCA, choisi dans les dossiers RH, ou une personne extérieure désignée par son nom. */
export interface Personne {
  agentId: number | null
  nom: string
  exterieure: boolean
}

/** Personne déjà enregistrée : sans dossier RH, son nom a été tapé. */
export const personne = (agentId?: number | null, nom?: string | null): Personne => ({
  agentId: agentId ?? null,
  nom: nom ?? '',
  exterieure: agentId == null && !!nom,
})

/** Ce que le serveur attend : l'agent, ou le nom, jamais les deux. */
export const agentDe = (p: Personne) => (p.exterieure ? null : p.agentId)
export const nomDe = (p: Personne) => (p.exterieure ? texte(p.nom) : null)
