import { useDonnees } from '../composants/outils.ts'
import type { SituationBons } from './types.ts'

/**
 * Bons au stock, par valeur suivie ; absent tant qu'aucun achat n'est enregistré. Les bons que la saisie
 * porte déjà (`deja`) restent disponibles pour elle.
 */
export function useStockDisponible(deja: Record<string, number> = {}): Record<string, number> | undefined {
  const { donnees } = useDonnees<SituationBons>('/api/vehicules/stock-bons')
  if (!donnees?.totaux?.length) return undefined
  return Object.fromEntries(donnees.totaux.map((t) => [t.valeur, t.auStock + (deja[t.valeur] ?? 0)]))
}
