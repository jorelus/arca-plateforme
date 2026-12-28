import { dateFr } from '../composants/outils.ts'
import { VALEURS_BONS, type Bon, type Echeance, type PlageBons } from './types.ts'

// Espace insécable : l'unité reste sur la ligne du nombre.
const INSECABLE = '\u00a0'
const FUSEAU = 'America/Port-au-Prince'

/** Kilométrage lisible ; vide s'il manque. */
export const km = (n: number | null | undefined) => (n == null ? '' : `${n.toLocaleString('fr-FR')}${INSECABLE}km`)

/** Montant en gourdes, avec les centimes quand il y en a. */
export const htg = (n: number | null | undefined) =>
  n == null ? '' : `${n.toLocaleString('fr-FR', { minimumFractionDigits: Number.isInteger(n) ? 0 : 2, maximumFractionDigits: 2 })}${INSECABLE}HTG`

/** Nombre de gallons lisible ; vide s'il manque. */
export const gallons = (n: number | null) => n == null ? '' : `${n.toLocaleString('fr-FR', { maximumFractionDigits: 2 })}${INSECABLE}gal`

/** Le chauffeur n'a pas encore rapporté les gallons ou le kilométrage. */
export const retourAttendu = (b: Bon) => b.vehiculeId != null && !b.annule && (b.gallons == null || b.kilometrage == null)

/** Distance parcourue avec un gallon. */
export const kmParGallon = (n: number | null | undefined) => (n == null ? '' : `${n.toLocaleString('fr-FR')}${INSECABLE}km/gal`)

/** « 3 × 5 000 + 2 × 250 » : bons remis, du plus grand au plus petit. */
export const detailBons = (coupures: Record<string, number>) =>
  Object.entries(coupures)
    .sort(([a], [b]) => Number(b) - Number(a))
    .map(([valeur, n]) => `${n} × ${Number(valeur).toLocaleString('fr-FR')}`)
    .join(' + ')

/** Montant des bons, en gourdes. */
export const montantBons = (coupures: Record<string, number> = {}) =>
  Object.entries(coupures).reduce((s, [valeur, n]) => s + Number(valeur) * n, 0)

/** « 24/12/2026 à 08:00 », à l'heure d'Haïti. */
export function dateHeure(iso: string | null | undefined): string {
  if (!iso) return ''
  const d = new Date(iso)
  const jour = d.toLocaleDateString('fr-FR', { timeZone: FUSEAU, day: '2-digit', month: '2-digit', year: 'numeric' })
  const heure = d.toLocaleTimeString('fr-FR', { timeZone: FUSEAU, hour: '2-digit', minute: '2-digit' })
  return `${jour} à ${heure}`
}

/** Instant du serveur vers un champ date et heure (AAAA-MM-JJTHH:MM), à l'heure d'Haïti. */
export function pourChamp(iso: string | null | undefined): string {
  if (!iso) return ''
  return new Date(iso).toLocaleString('sv-SE', { timeZone: FUSEAU }).slice(0, 16).replace(' ', 'T')
}

/** « décembre 2026 » à partir de « 2026-12 ». */
export function moisFr(mois: string): string {
  const [a, m] = mois.split('-').map(Number)
  return new Date(a, m - 1, 1).toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' })
}

/** Texte de champ vers le serveur : vide = absent. */
export const texte = (v: string) => (v.trim() === '' ? null : v.trim())
/** Nombre de champ vers le serveur ; la virgule décimale est acceptée. */
export const nombre = (v: string) => (v.trim() === '' ? null : Number(v.trim().replace(',', '.')))

/** Nombres saisis par valeur, vers le serveur. */
export const enCoupures = (nombres: Record<string, string>): Record<string, number> =>
  Object.fromEntries(VALEURS_BONS.map((valeur) => [valeur, nombre(nombres[valeur] ?? '') ?? 0]))
/** « 001201 à 001250 ». */
export const enPlage = (p: PlageBons) => (p.nombre === 1 ? p.premier : `${p.premier} à ${p.dernier}`)
/** Nombre de bons du premier au dernier numéro ; vide si les deux ne vont pas ensemble. */
export function nombreDeBons(premier: string, dernier: string): number | null {
  const [a, z] = [premier, dernier].map((n) => /^(.*?)(\d+)$/.exec(n.trim().toUpperCase()))
  const n = a && z && a[1] === z[1] ? Number(z[2]) - Number(a[2]) + 1 : 0
  return n > 0 ? n : null
}
/** Numéros choisis par valeur ; vides, SIGA prend les suivants. */
export const enNumeros = (saisis: Record<string, string>) => Object.fromEntries(Object.entries(saisis).filter(([, n]) => n.trim() !== ''))
/** Bons enregistrés, vers les champs de saisie. */
export const enSaisie = (coupures: Record<string, number> = {}): Record<string, string> =>
  Object.fromEntries(Object.entries(coupures).map(([valeur, n]) => [valeur, String(n)]))

/** Échéance en clair : date, kilométrage, ou les deux. */
export function quand(e: Echeance): string {
  if (e.nature === 'RELEVE') return `à relever depuis le ${dateFr(e.date)}`
  if (e.nature === 'SIGNALEMENT') return `signalé le ${dateFr(e.date)}`
  if (e.nature === 'INCIDENT') return `arrivé le ${dateFr(e.date)}`
  const parties = []
  if (e.date) parties.push(`le ${dateFr(e.date)}`)
  if (e.kilometrage != null) parties.push(`à ${km(e.kilometrage)} (compteur : ${km(e.kilometrageActuel)})`)
  return parties.join(' ou ')
}
