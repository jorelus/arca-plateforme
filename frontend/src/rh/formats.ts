/** Formats imposés du dossier : téléphone avec indicatif du pays, NIF 000-000-000-0. */

/** Indicatifs proposés, Haïti en tête ; la liste couvre la diaspora et les pays voisins. */
export const INDICATIFS: { pays: string; code: string }[] = [
  { pays: 'Haïti', code: '+509' },
  { pays: 'États-Unis / Canada', code: '+1' },
  { pays: 'République dominicaine', code: '+1' },
  { pays: 'France', code: '+33' },
  { pays: 'Guadeloupe / Saint-Martin', code: '+590' },
  { pays: 'Martinique', code: '+596' },
  { pays: 'Guyane', code: '+594' },
  { pays: 'Chili', code: '+56' },
  { pays: 'Brésil', code: '+55' },
  { pays: 'Mexique', code: '+52' },
  { pays: 'Cuba', code: '+53' },
  { pays: 'Panama', code: '+507' },
  { pays: 'Venezuela', code: '+58' },
  { pays: 'Argentine', code: '+54' },
  { pays: 'Belgique', code: '+32' },
  { pays: 'Suisse', code: '+41' },
  { pays: 'Espagne', code: '+34' },
  { pays: 'Royaume-Uni', code: '+44' },
  { pays: 'Sénégal', code: '+221' },
  { pays: "Côte d'Ivoire", code: '+225' },
]

/** Sépare « +509 3712-3456 » en indicatif et numéro ; un ancien numéro sans indicatif est haïtien. */
export function decouperTelephone(valeur: string): { pays: string; numero: string } {
  const v = valeur.trimStart()
  const m = /^(\+\d{1,4}) (.*)$/.exec(v)
  const connu = m && INDICATIFS.find((i) => i.code === m[1])
  return connu ? { pays: connu.pays, numero: m[2] } : { pays: 'Haïti', numero: v }
}

/** Numéro haïtien : huit chiffres écrits 3712-3456. Ailleurs : chiffres, espaces et tirets. */
export function formaterNumero(pays: string, saisi: string): string {
  if (pays !== 'Haïti') return saisi.replace(/[^\d -]/g, '').slice(0, 20)
  const c = saisi.replace(/\D/g, '').slice(0, 8)
  return c.length > 4 ? `${c.slice(0, 4)}-${c.slice(4)}` : c
}

/** Met les chiffres tapés au format 000-000-000-0 au fil de la saisie. */
export function formaterNif(saisi: string): string {
  const c = saisi.replace(/\D/g, '').slice(0, 10)
  return [c.slice(0, 3), c.slice(3, 6), c.slice(6, 9), c.slice(9)].filter((p) => p !== '').join('-')
}

/** Montant en gourdes : 45 000,00 HTG. */
export function montantGourdes(n: number): string {
  return `${n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} HTG`
}

/** Numéro de carte par groupes de 4 chiffres, au fil de la saisie. */
export function formaterCarte(saisi: string): string {
  return saisi.replace(/\D/g, '').slice(0, 19).replace(/(\d{4})(?=\d)/g, '$1 ')
}
