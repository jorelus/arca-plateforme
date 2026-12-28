export type EtapeConnexion = 'TOTP_A_SAISIR' | 'MOT_DE_PASSE_A_CHANGER' | 'TOTP_A_CONFIGURER'

export interface UtilisateurSession {
  id: number
  identifiant: string
  nomComplet: string
  directionId: number | null
  roles: string[]
  permissions: string[]
}

export interface EtatSession {
  connecte: boolean
  etape: EtapeConnexion | null
  utilisateur: UtilisateurSession | null
  dureeInactiviteMax: number | null
  /** Identifiant de l'administrateur qui voit la plateforme comme cet agent (lecture seule). */
  apercuPar?: string | null
  /** À l'étape du code : durée proposée pour « Se souvenir de cet appareil » (démo seulement). */
  appareilConfianceJours?: number | null
}

/** État de départ : personne n'est connecté. */
export const DECONNECTE: EtatSession = {
  connecte: false,
  etape: null,
  utilisateur: null,
  dureeInactiviteMax: null,
  apercuPar: null,
}
