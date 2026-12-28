import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { api, EVENEMENT_SESSION_EXPIREE } from '../api/client.ts'
import { ContexteAuth } from './contexte.ts'
import { DECONNECTE, type EtatSession } from './types.ts'

/** Garde l'état de la session pour toute l'application ; il est lu au démarrage. */
export function FournisseurAuth({ children }: { children: ReactNode }) {
  const [etat, setEtat] = useState<EtatSession>(DECONNECTE)
  const [chargement, setChargement] = useState(true)
  const [message, setMessage] = useState<string | null>(null)

  useEffect(() => {
    api
      .get<EtatSession>('/api/auth/session')
      .then(setEtat)
      .catch(() => setEtat(DECONNECTE))
      .finally(() => setChargement(false))
  }, [])

  const mettreAJour = useCallback((nouvel: EtatSession) => {
    setMessage(null)
    setEtat(nouvel)
  }, [])

  // Ferme la session ; le message éventuel s'affiche sur la page de connexion.
  const deconnecter = useCallback(async (msg?: string) => {
    try {
      await api.post('/api/auth/deconnexion')
    } catch {
      // la session est peut-être déjà fermée côté serveur
    }
    setEtat(DECONNECTE)
    setMessage(msg ?? null)
  }, [])

  useEffect(() => {
    const surExpiration = () => {
      setEtat(DECONNECTE)
      setMessage('Votre session a expiré. Reconnectez-vous.')
    }
    window.addEventListener(EVENEMENT_SESSION_EXPIREE, surExpiration)
    return () => window.removeEventListener(EVENEMENT_SESSION_EXPIREE, surExpiration)
  }, [])

  const aPermission = useCallback(
    (code: string) => etat.utilisateur?.permissions.includes(code) ?? false,
    [etat],
  )

  return (
    <ContexteAuth.Provider value={{ etat, chargement, message, mettreAJour, deconnecter, aPermission }}>
      {children}
    </ContexteAuth.Provider>
  )
}
