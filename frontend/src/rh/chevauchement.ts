/** Congé à cheval sur deux exercices : jours ouvrables de part et d'autre du changement d'exercice. */
export interface Chevauchement {
  exerciceDebut: string
  joursExerciceDebut: number
  exerciceSuivant: string
  joursExerciceSuivant: number
}

const jours = (n: number) => `${n} jour${n > 1 ? 's' : ''}`

/** Mention à afficher (Orelus, 21 déc. 2026 : SIGA doit signaler un congé sur deux exercices). */
export function texteChevauchement(c: Chevauchement): string {
  return (
    `Ce congé chevauche deux exercices : ${jours(c.joursExerciceDebut)} sur l'exercice ${c.exerciceDebut} et ` +
    `${jours(c.joursExerciceSuivant)} sur l'exercice ${c.exerciceSuivant}. Tous sont imputés sur l'exercice ${c.exerciceDebut}.`
  )
}
