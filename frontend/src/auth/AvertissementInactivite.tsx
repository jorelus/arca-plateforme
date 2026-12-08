import { useEffect, useRef, useState } from 'react'
import { api, EVENEMENT_ACTIVITE } from '../api/client.ts'
import { useAuth } from './useAuth.ts'

/** Délai d'avertissement avant l'expiration de la session (ENF-03). */
export const PREAVIS_SECONDES = 120

/**
 * Prévient l'utilisateur deux minutes avant l'expiration de sa session (30 minutes sans
 * échange avec le serveur, D-40), puis le renvoie à l'écran de connexion.
 */
export default function AvertissementInactivite() {
  const { etat, deconnecter } = useAuth()
  const duree = etat.dureeInactiviteMax ?? 1800
  // Secondes écoulées depuis le dernier échange avec le serveur.
  const inactivite = useRef(0)
  const [restant, setRestant] = useState<number | null>(null)

  useEffect(() => {
    const surActivite = () => {
      inactivite.current = 0
      setRestant(null)
    }
    window.addEventListener(EVENEMENT_ACTIVITE, surActivite)
    const minuterie = setInterval(() => {
      inactivite.current += 1
      const reste = duree - inactivite.current
      if (reste <= 0) {
        deconnecter('Votre session a expiré après 30 minutes d’inactivité. Reconnectez-vous.')
      } else if (reste <= PREAVIS_SECONDES) {
        setRestant(reste)
      }
    }, 1000)
    return () => {
      window.removeEventListener(EVENEMENT_ACTIVITE, surActivite)
      clearInterval(minuterie)
    }
  }, [duree, deconnecter])

  if (restant === null) return null

  const minutes = Math.floor(restant / 60)
  const secondes = String(restant % 60).padStart(2, '0')
  return (
    <div className="voile" role="alertdialog" aria-modal="true" aria-labelledby="titre-expiration">
      <div className="dialogue">
        <h2 id="titre-expiration">Votre session va expirer</h2>
        <p>
          Sans action de votre part, vous serez déconnecté dans {minutes} min {secondes} s.
        </p>
        <div className="actions">
          <button onClick={() => api.get('/api/auth/session')}>Rester connecté</button>
          <button className="secondaire" onClick={() => deconnecter()}>
            Se déconnecter
          </button>
        </div>
      </div>
    </div>
  )
}
