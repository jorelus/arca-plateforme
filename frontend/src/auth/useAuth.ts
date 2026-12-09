import { useContext } from 'react'
import { ContexteAuth, type ValeurAuth } from './contexte.ts'

export function useAuth(): ValeurAuth {
  const valeur = useContext(ContexteAuth)
  if (!valeur) throw new Error('useAuth doit être utilisé dans FournisseurAuth')
  return valeur
}
