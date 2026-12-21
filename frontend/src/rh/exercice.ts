/** Exercice en cours, désigné par l'année où il commence : il débute le 1er octobre. */
export function exerciceCourant(d = new Date()): number {
  return d.getMonth() >= 9 ? d.getFullYear() : d.getFullYear() - 1
}
