import { nombre } from './formats.ts'
import { LIBELLES_OPERATION, type Intervalle, type Operation } from './types.ts'

/** Champs de saisie d'une fréquence d'entretien. */
export type SaisieFrequence = { operation: Operation; kilometres: string; mois: string; propre: boolean }

/** Fréquences reçues du serveur, prêtes pour le formulaire. */
export const enSaisieFrequences = (liste: Intervalle[]): SaisieFrequence[] =>
  (Object.keys(LIBELLES_OPERATION) as Operation[]).map((operation) => {
    const i = liste.find((x) => x.operation === operation)
    return { operation, kilometres: String(i?.kilometres ?? ''), mois: String(i?.mois ?? ''), propre: i?.propre ?? false }
  })

export const enFrequences = (lignes: SaisieFrequence[]) =>
  lignes.map((l) => ({ operation: l.operation, kilometres: nombre(l.kilometres), mois: nombre(l.mois), propre: l.propre }))
