import type { DirectionVue, TypeDirection } from './types.ts'

const LONGUEUR_CODE = 20

/**
 * Aperçu du code que le serveur attribuera si le champ Code reste vide (OrganigrammeService.genererCode) :
 * numéroté par niveau, DIR-01, UNI-01, CEL-01 ; un service reprend le code de son rattachement suivi
 * de -S01 (DIR-01-S01) ; une section, celui de son service suivi de -01. Premier numéro libre.
 * Le serveur reste seul juge : ce n'est qu'un aperçu.
 */
export function apercuCode(
  type: TypeDirection,
  _libelle: string,
  _sigle: string,
  parent: DirectionVue | null,
  directions: DirectionVue[],
  exclu?: number,
): string {
  const prefixe =
    type === 'DIRECTION'
      ? 'DIR-'
      : type === 'UNITE'
        ? 'UNI-'
        : type === 'CELLULE'
          ? 'CEL-'
          : type === 'SERVICE'
            ? `${parent ? `${parent.code}-` : ''}S`
            : type === 'SECTION'
              ? parent
                ? `${parent.code}-`
                : 'SEC-'
              : 'ENT-'
  const pris = new Set(directions.filter((d) => d.id !== exclu).map((d) => d.code.toUpperCase()))
  for (let n = 1; ; n++) {
    const numero = String(n).padStart(2, '0')
    const code = prefixe.slice(0, LONGUEUR_CODE - numero.length) + numero
    if (!pris.has(code)) return code
  }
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
