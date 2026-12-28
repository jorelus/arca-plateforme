import type { Compagnie } from './types.ts'

/** Saisie d'une fiche de compagnie dans les formulaires. */
export interface SaisieCompagnie {
  raisonSociale: string
  sigle: string
  typeId: number | ''
  identifiantLegal: string
  adresse: string
  telephone: string
  courriel: string
  representant: string
}

/** Valeurs de départ du formulaire : la fiche existante, ou des champs vides. */
export function saisieDe(c?: Compagnie): SaisieCompagnie {
  return {
    raisonSociale: c?.raisonSociale ?? '',
    sigle: c?.sigle ?? '',
    typeId: c?.typeId ?? '',
    identifiantLegal: c?.identifiantLegal ?? '',
    adresse: c?.adresse ?? '',
    telephone: c?.telephone ?? '',
    courriel: c?.courriel ?? '',
    representant: c?.representant ?? '',
  }
}

/** Prépare la saisie pour le serveur : un champ vide devient null. */
export function versApi(s: SaisieCompagnie) {
  const vide = (v: string) => (v.trim() === '' ? null : v.trim())
  return {
    raisonSociale: s.raisonSociale.trim(),
    sigle: vide(s.sigle),
    typeId: s.typeId === '' ? null : s.typeId,
    identifiantLegal: vide(s.identifiantLegal),
    adresse: vide(s.adresse),
    telephone: vide(s.telephone),
    courriel: vide(s.courriel),
    representant: vide(s.representant),
  }
}
