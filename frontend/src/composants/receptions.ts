import { personne, type Personne } from '../vehicules/personne.ts'
import type { NomIcone } from './Icone.tsx'
import { useDonnees } from './outils.ts'

/** Remise dont la réception se signe, quel que soit le module (Orelus, 28 déc. 2026). */
export interface Reception {
  url: string
  /** Recherche des agents à qui l'on remet, selon les droits du module. */
  urlAgents: string
  /** « des bons » et « les bons », pour les titres et les consignes. */
  mots: { de: string; le: string }
  icone: NomIcone
  /** Personne attendue, proposée à la signature. */
  destinataire: Personne
  version?: number
  aSigner?: boolean
  signee?: boolean
  signatureAVerifier?: boolean
  peutConfirmer?: boolean
}

/** Reçu signé, commun à toutes les remises. */
export interface RecuReception {
  signataire: string
  avecCompte: boolean
  exterieur: boolean
  /** Tracée à l'écran, ou celle du dossier RH apposée quand la personne a confirmé avec son compte. */
  image: string | null
  aVerifier: boolean
  motifDoute: string | null
  /** En cas de doute, pour ceux qui vérifient. */
  signatureDossier: string | null
  beneficiaire: string
  remisPar: string
  signeLe: string
}

/** Reçu du Stock ou du Patrimoine : ce qui a été remis est un texte figé à la signature. */
export interface RecuObjet extends RecuReception {
  contenu: string
}

/** Sortes de remises du Stock et du Patrimoine, comme dans l'adresse du serveur. */
export type ObjetRemis = 'services' | 'distributions' | 'affectations'

export interface EtatRemise {
  id: number
  beneficiaire: string
  contenu: string
  agentId: number | null
  agent: string | null
  aSigner: boolean
  signee: boolean
  aVerifier: boolean
  remettre: boolean
  confirmer: boolean
}

const MOTS: Record<ObjetRemis, Pick<Reception, 'mots' | 'icone'>> = {
  services: { mots: { de: 'des articles', le: 'les articles' }, icone: 'document' },
  distributions: { mots: { de: 'des articles', le: 'les articles' }, icone: 'document' },
  affectations: { mots: { de: 'du bien', le: 'le bien' }, icone: 'etiquette' },
}

export const receptionDe = (objet: ObjetRemis, e: EtatRemise): Reception => {
  const url = `/api/receptions/${objet}/${e.id}`
  return {
    ...MOTS[objet],
    url,
    urlAgents: `${url}/agents`,
    destinataire: personne(e.agentId, e.agent),
    aSigner: e.aSigner,
    signee: e.signee,
    signatureAVerifier: e.aVerifier,
    peutConfirmer: e.confirmer,
  }
}

/** État de la signature de plusieurs remises, en un seul appel ; une remise sans état ne se signe pas. */
export function useReceptions(objet: ObjetRemis, ids: (number | null | undefined)[] | undefined) {
  const connus = (ids ?? []).filter((i) => i != null)
  const { donnees, recharger } = useDonnees<EtatRemise[]>(connus.length > 0 ? `/api/receptions/${objet}?ids=${connus.join(',')}` : null)
  return { etat: (id: number | null | undefined) => donnees?.find((e) => e.id === id), recharger }
}
