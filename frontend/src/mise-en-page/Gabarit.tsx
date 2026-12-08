import { NavLink, Outlet } from 'react-router-dom'

/** Gabarit commun : en-tête, menu des modules et zone de contenu. */
export default function Gabarit() {
  return (
    <div className="gabarit">
      <header className="entete">
        <span className="entete-titre">ARCA</span>
        <span className="entete-sous-titre">Plateforme de gestion interne</span>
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
