import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { api } from '../api/client.ts'
import { dateHeureFr } from '../composants/outils.ts'

interface NotificationVue {
  id: number
  module: string
  type: string
  titre: string
  message: string | null
  lien: string | null
  creeLe: string
  lue: boolean
}

/**
 * Notifications dans l'application (SOC-12). Rechargées à chaque changement de page et à
 * l'ouverture du panneau, sans interrogation périodique : une interrogation régulière
 * empêcherait la session d'expirer après 30 minutes d'inactivité (D-40).
 */
export default function Cloche() {
  const [nonLues, setNonLues] = useState(0)
  const [liste, setListe] = useState<NotificationVue[]>([])
  const [ouvert, setOuvert] = useState(false)
  const { pathname } = useLocation()
  const naviguer = useNavigate()

  // Recharge les notifications ; une erreur est ignorée, la cloche garde la liste précédente.
  const charger = () =>
    api
      .get<{ nonLues: number; dernieres: NotificationVue[] }>('/api/notifications')
      .then((r) => {
        setNonLues(r.nonLues)
        setListe(r.dernieres)
      })
      .catch(() => undefined)

  useEffect(() => {
    charger()
  }, [pathname])

  const ouvrir = async (n: NotificationVue) => {
    if (!n.lue) await api.post(`/api/notifications/${n.id}/lue`).catch(() => undefined)
    setOuvert(false)
    charger()
    if (n.lien) naviguer(n.lien)
  }

  const toutLire = async () => {
    await api.post('/api/notifications/lues').catch(() => undefined)
    charger()
  }

  return (
    <div className="cloche">
      <button
        className="bouton-icone"
        title="Notifications"
        aria-label={`Notifications${nonLues ? ` (${nonLues} non lues)` : ''}`}
        aria-expanded={ouvert}
        onClick={() => {
          if (!ouvert) charger()
          setOuvert(!ouvert)
        }}
      >
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
          strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M6 8a6 6 0 1 1 12 0c0 7 3 8 3 8H3s3-1 3-8" />
          <path d="M10 20a2 2 0 0 0 4 0" />
        </svg>
        {nonLues > 0 && <span className="compteur" aria-hidden="true">{nonLues > 99 ? '99+' : nonLues}</span>}
      </button>
      {ouvert && (
        <div className="panneau-notifications" role="region" aria-label="Notifications">
          <div className="panneau-entete">
            <strong>Notifications</strong>
            {nonLues > 0 && (
              <button className="lien" onClick={toutLire}>
                Tout marquer comme lu
              </button>
            )}
          </div>
          {liste.length === 0 && <p className="discret">Aucune notification.</p>}
          <ul>
            {liste.map((n) => (
              <li key={n.id} className={n.lue ? 'lue' : ''}>
                <button className="notification" onClick={() => ouvrir(n)}>
                  <strong>{n.titre}</strong>
                  {n.message && <span>{n.message}</span>}
                  <span className="discret">{dateHeureFr(n.creeLe)}</span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
