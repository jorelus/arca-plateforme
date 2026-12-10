import type { Anciennete, EntiteVue } from './types.ts'

export function ancienneteTexte(a: Anciennete): string {
  const ans = a.annees === 0 ? '' : `${a.annees} an${a.annees > 1 ? 's' : ''}`
  const mois = a.mois === 0 ? '' : `${a.mois} mois`
  return [ans, mois].filter(Boolean).join(' et ') || "Moins d'un mois"
}

export function tailleTexte(octets: number): string {
  if (octets < 1024) return `${octets} o`
  if (octets < 1024 * 1024) return `${Math.round(octets / 1024)} Ko`
  return `${(octets / (1024 * 1024)).toFixed(1)} Mo`
}

/** Heure « 08:05:00 » affichée « 08:05 ». */
export function heure(h: string | null | undefined): string {
  return h ? h.slice(0, 5) : ''
}

/** Mois courant à l'heure d'Haïti, au format AAAA-MM. */
export function moisCourant(): string {
  return new Date().toLocaleDateString('en-CA', { timeZone: 'America/Port-au-Prince' }).slice(0, 7)
}

/** Ordonne les entités en arbre (parents avant enfants), avec leur niveau. */
export function enArbre(entites: EntiteVue[]): { entite: EntiteVue; niveau: number }[] {
  const ids = new Set(entites.map((e) => e.id))
  const enfants = new Map<number | null, EntiteVue[]>()
  for (const e of entites) {
    const parent = e.parentId !== null && ids.has(e.parentId) ? e.parentId : null
    enfants.set(parent, [...(enfants.get(parent) ?? []), e])
  }
  const resultat: { entite: EntiteVue; niveau: number }[] = []
  const parcourir = (parent: number | null, niveau: number) => {
    for (const e of (enfants.get(parent) ?? []).sort((a, b) => a.libelle.localeCompare(b.libelle, 'fr'))) {
      resultat.push({ entite: e, niveau })
      parcourir(e.id, niveau + 1)
    }
  }
  parcourir(null, 0)
  return resultat
}
