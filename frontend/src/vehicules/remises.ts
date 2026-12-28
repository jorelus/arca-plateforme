import { personne, type Personne } from './personne.ts'
import type { Bon, Dotation } from './types.ts'

/** Remise dont la réception se signe : une dotation, ou des bons donnés pour un véhicule. */
export interface RemiseASigner {
  url: string
  pour: string
  destinataire: Personne
  coupures: Record<string, number>
  numeros?: Dotation['numeros']
  version: number
  aSigner?: boolean
  signee?: boolean
  signatureAVerifier?: boolean
  peutConfirmer?: boolean
}

/** La personne attendue est proposée : l'agent, le membre du Conseil, ou personne en particulier pour une entité. */
export const remiseDotation = (d: Dotation): RemiseASigner => ({
  ...d,
  url: `/api/vehicules/dotations/${d.id}`,
  pour: d.beneficiaire,
  destinataire: d.agentId != null ? personne(d.agentId, d.beneficiaire) : personne(null, d.membreConseil),
})

export const remiseBon = (b: Bon): RemiseASigner => ({
  ...b,
  url: `/api/vehicules/bons/${b.id}`,
  pour: `${b.numero}, ${b.beneficiaire}`,
  destinataire: personne(b.retireParId, b.retirePar),
})
