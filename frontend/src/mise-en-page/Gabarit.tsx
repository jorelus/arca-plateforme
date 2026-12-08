import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'

/** Gabarit commun : en-tête, menu des modules et zone de contenu. */
export default function Gabarit() {
  const { etat, deconnecter } = useAuth()
  return (
    <div className="gabarit">
      <header className="entete">
        <span className="entete-titre">ARCA</span>
        <span className="entete-sous-titre">Plateforme de gestion interne</span>
        <span className="entete-utilisateur">
          {etat.utilisateur?.nomComplet}
          <button className="lien-entete" onClick={() => deconnecter()}>
            Se déconnecter
          </button>
        </span>
      </header>
      <nav className="menu" aria-label="Menu principal">
        <NavLink to="/" end>
          Accueil
        </NavLink>
      </nav>
      <main className="contenu">
        <Outlet />
      </main>
    </div>
  )
}
