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
        className="lien-entete"
        aria-label={`Notifications${nonLues ? ` (${nonLues} non lues)` : ''}`}
        aria-expanded={ouvert}
        onClick={() => {
          if (!ouvert) charger()
          setOuvert(!ouvert)
        }}
      >
        Notifications{nonLues > 0 && <span className="compteur">{nonLues}</span>}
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
