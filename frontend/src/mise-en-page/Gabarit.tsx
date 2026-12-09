import { Link, NavLink, Outlet } from 'react-router-dom'
import Cloche from '../notifications/Cloche.tsx'
import { useAuth } from '../auth/useAuth.ts'

/** Gabarit commun : en-tête, menu des modules et zone de contenu. */
export default function Gabarit() {
  const { etat, deconnecter, aPermission } = useAuth()
  const administration = [
    { lien: '/administration/organigramme', libelle: 'Organigramme', permission: 'SOCLE_ORGANIGRAMME_LIRE' },
    { lien: '/administration/comptes', libelle: 'Comptes', permission: 'SOCLE_UTILISATEUR_LIRE' },
    { lien: '/administration/roles', libelle: 'Rôles', permission: 'SOCLE_ROLE_LIRE' },
    { lien: '/administration/journal', libelle: "Journal d'audit", permission: 'SOCLE_AUDIT_LIRE' },
  ].filter((e) => aPermission(e.permission))
  return (
    <div className="gabarit">
      <header className="entete">
        <span className="entete-titre">ARCA</span>
        <span className="entete-sous-titre">Plateforme de gestion interne</span>
        <span className="entete-utilisateur">
          <Cloche />
          <Link to="/profil" className="lien-profil">
            {etat.utilisateur?.nomComplet}
          </Link>
          <button className="lien-entete" onClick={() => deconnecter()}>
            Se déconnecter
          </button>
        </span>
      </header>
      <nav className="menu" aria-label="Menu principal">
        <NavLink to="/" end>
          Accueil
        </NavLink>
        {administration.length > 0 && <span className="menu-section">Administration</span>}
        {administration.map((e) => (
          <NavLink key={e.lien} to={e.lien}>
            {e.libelle}
          </NavLink>
        ))}
      </nav>
      <main className="contenu">
        <Outlet />
      </main>
    </div>
  )
}
