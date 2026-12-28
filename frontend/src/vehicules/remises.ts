import type { Reception } from '../composants/receptions.ts'
import { personne } from './personne.ts'
import type { Bon, Dotation } from './types.ts'

/** Remise de bons à signer : une dotation, ou des bons donnés pour un véhicule. */
export interface RemiseASigner extends Reception {
  pour: string
  coupures: Record<string, number>
  numeros?: Dotation['numeros']
}

const BONS = { mots: { de: 'des bons', le: 'les bons' }, icone: 'carburant', urlAgents: '/api/vehicules/agents' } as const

/** La personne attendue est proposée : l'agent, le membre du Conseil, ou personne en particulier pour une entité. */
export const remiseDotation = (d: Dotation): RemiseASigner => ({
  ...BONS,
  ...d,
  url: `/api/vehicules/dotations/${d.id}`,
  pour: d.beneficiaire,
  destinataire: d.agentId != null ? personne(d.agentId, d.beneficiaire) : personne(null, d.membreConseil),
})

export const remiseBon = (b: Bon): RemiseASigner => ({
  ...BONS,
  ...b,
  url: `/api/vehicules/bons/${b.id}`,
  pour: `${b.numero}, ${b.beneficiaire}`,
  destinataire: personne(b.retireParId, b.retirePar),
})
