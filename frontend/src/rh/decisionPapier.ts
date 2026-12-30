/** Titre d'une décision ; DGA : par délégation de signature du DG ; INTERIM : sur papier, par son intérimaire extérieur. */
export type TitreDecision = 'DG' | 'DGA' | 'INTERIM'

/** Le prêt interne du DG revient au ministre, sur papier lui aussi. */
export type TitreDecisionPret = TitreDecision | 'MINISTRE'

/** Celui dont la personne connectée peut enregistrer la décision, et les jours où il a pu signer. */
export interface SignatairePapier {
  /** Vide pour le ministre : la personne qui enregistre écrit son nom, comme sur le document. */
  nom: string | null
  fonction: string
  du: string
  au: string
}

/** Décision déjà enregistrée, avec son document signé. */
export interface PapierSigne {
  signataire: string
  signeeLe: string
  enregistreePar: string
  enregistreeLe: string
}

/** « Décision du DG », pour l'en-tête d'une réponse. */
export const decisionDe = (titre: TitreDecision) =>
  titre === 'INTERIM' ? "Décision de l'intérimaire du DG" : `Décision du ${titre}`
