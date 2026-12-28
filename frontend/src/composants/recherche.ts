/** Texte sans accents ni majuscules, pour comparer « Rene » et « René ». */
const simple = (v: string) => v.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

/** Vrai si chaque mot recherché se trouve dans l'un des textes ; une recherche vide garde tout. */
export function correspond(recherche: string, ...textes: (string | null | undefined)[]): boolean {
  const contenu = simple(textes.filter(Boolean).join(' '))
  return simple(recherche)
    .split(/\s+/)
    .every((mot) => contenu.includes(mot))
}
