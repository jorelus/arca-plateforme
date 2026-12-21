/**
 * Congé à cheval sur deux exercices : jours déduits de chacun. Ceux qui tombent dans le nouvel exercice,
 * et ceux de l'exercice qui finit que son solde ne couvre plus, sont pris sur le nouvel exercice.
 */
export interface Chevauchement {
  exerciceDebut: string
  joursExerciceDebut: number
  exerciceSuivant: string
  joursExerciceSuivant: number
}

const jours = (n: number) => `${n} jour${n > 1 ? 's' : ''}`

/** Mention à afficher (Orelus, 21 déc. 2026 : SIGA doit signaler un congé sur deux exercices). */
export function texteChevauchement(c: Chevauchement): string {
  if (c.joursExerciceSuivant === 0) {
    return `Ce congé chevauche deux exercices : tous ses jours sont déduits de l'exercice ${c.exerciceDebut}.`
  }
  return (
    `Ce congé chevauche deux exercices : ${jours(c.joursExerciceDebut)} déduit${c.joursExerciceDebut > 1 ? 's' : ''} ` +
    `de l'exercice ${c.exerciceDebut} et ${jours(c.joursExerciceSuivant)} de l'exercice ${c.exerciceSuivant}.`
  )
}
