import type { DirectionVue, TypeDirection } from './types.ts'

/** Mêmes petits mots ignorés que le serveur (OrganigrammeService.MOTS_VIDES). */
const MOTS_VIDES = new Set([
  'DE',
  'DES',
  'DU',
  'D',
  'LA',
  'LE',
  'LES',
  'L',
  'ET',
  'A',
  'AU',
  'AUX',
  'EN',
  'POUR',
  'SUR',
  'PAR',
])
const LONGUEUR_CODE = 20

const sansAccents = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toUpperCase()
const lettres = (s: string) => sansAccents(s).replace(/[^A-Z0-9]/g, '')
const initiales = (libelle: string) =>
  sansAccents(libelle)
    .split(/[^A-Z0-9]+/)
    .filter((m) => m && !MOTS_VIDES.has(m))
    .map((m) => m[0])
    .join('')
const couper = (s: string, max: number) => {
  const c = s.length <= max ? s : s.slice(0, max)
  return c.endsWith('-') ? c.slice(0, -1) : c
}

/**
 * Aperçu du code que le serveur attribuera si le champ Code reste vide : le sigle, sinon les
 * initiales du libellé ; un service ou une section reprend le code de son rattachement (DAF-SC) ;
 * -2, -3… en cas de doublon. Le serveur reste seul juge : ce n'est qu'un aperçu.
 */
export function apercuCode(
  type: TypeDirection,
  libelle: string,
  sigle: string,
  parent: DirectionVue | null,
  directions: DirectionVue[],
  exclu?: number,
): string {
  let base = lettres(sigle) || initiales(libelle)
  if (!base) return ''
  if (parent && (type === 'SERVICE' || type === 'SECTION')) base = `${parent.code}-${base}`
  const pris = new Set(directions.filter((d) => d.id !== exclu).map((d) => d.code))
  const voulu = couper(base, LONGUEUR_CODE)
  let code = voulu
  for (let n = 2; pris.has(code); n++) {
    const suffixe = `-${n}`
    code = couper(voulu, LONGUEUR_CODE - suffixe.length) + suffixe
  }
  return code
}

/** Chemin d'une entité depuis la racine : « DG › DAF › Service comptable ». */
export function chemin(d: DirectionVue, parId: Map<number, DirectionVue>): DirectionVue[] {
  const resultat: DirectionVue[] = []
  const vus = new Set<number>()
  for (
    let x: DirectionVue | undefined = d;
    x && !vus.has(x.id);
    x = x.parentId === null ? undefined : parId.get(x.parentId)
  ) {
    vus.add(x.id)
    resultat.unshift(x)
  }
  return resultat
}

/** Intitulé du responsable selon le niveau (le serveur renvoie le même dans titreResponsable). */
export function titreResponsable(type: TypeDirection): string {
  return {
    CONSEIL_ADMINISTRATION: "Président du conseil d'administration",
    DIRECTION_GENERALE: 'Directeur général',
    DIRECTION: 'Directeur',
    UNITE: 'Coordonnateur',
    CELLULE: 'Responsable de cellule',
    SERVICE: 'Chef de service',
    SECTION: 'Chef de section',
  }[type]
}
