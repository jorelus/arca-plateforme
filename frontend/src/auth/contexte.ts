import { createContext } from 'react'
import type { EtatSession } from './types.ts'

export interface ValeurAuth {
  etat: EtatSession
  chargement: boolean
  /** Message affiché sur l'écran de connexion (par exemple après une expiration). */
  message: string | null
  mettreAJour: (etat: EtatSession) => void
  deconnecter: (message?: string) => Promise<void>
  aPermission: (code: string) => boolean
}

export const ContexteAuth = createContext<ValeurAuth | null>(null)
