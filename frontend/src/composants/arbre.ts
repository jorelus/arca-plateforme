import type { DirectionVue } from '../administration/types.ts'

/** Parcours en profondeur : chaque entité suivie des entités qui lui sont rattachées. */
export function ordonnerEnArbre(directions: DirectionVue[]) {
  const enfants = new Map<number | null, DirectionVue[]>()
  for (const d of directions) {
    const liste = enfants.get(d.parentId) ?? []
    liste.push(d)
    enfants.set(d.parentId, liste)
  }
  const ids = new Set(directions.map((d) => d.id))
  const racines = directions.filter((d) => d.parentId === null || !ids.has(d.parentId))
  const resultat: { direction: DirectionVue; niveau: number }[] = []
  const visiter = (d: DirectionVue, niveau: number) => {
    resultat.push({ direction: d, niveau })
    for (const e of (enfants.get(d.id) ?? []).sort((a, b) => a.libelle.localeCompare(b.libelle, 'fr'))) {
      visiter(e, niveau + 1)
    }
  }
  racines.forEach((r) => visiter(r, 0))
  return resultat
}
