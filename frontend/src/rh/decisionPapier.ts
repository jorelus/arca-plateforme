/** Titre d'une décision ; DGA : par délégation de signature du DG ; INTERIM : sur papier, par son intérimaire extérieur. */
export type TitreDecision = 'DG' | 'DGA' | 'INTERIM'

/** Intérimaire extérieur du DG dont la personne connectée peut enregistrer la décision, et les jours où il a pu signer. */
export interface Interimaire {
  nom: string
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
