import { Link, NavLink, Outlet } from 'react-router-dom'
import Cloche from '../notifications/Cloche.tsx'
import { useAuth } from '../auth/useAuth.ts'
import { ACCES_STOCK } from '../stock/acces.ts'

/** Gabarit commun (charte des maquettes) : menu bleu marine à gauche, barre blanche en haut, contenu. */
export default function Gabarit() {
  const { etat, deconnecter, aPermission } = useAuth()
  const administration = [
    { lien: '/administration/organigramme', libelle: 'Organigramme', permission: 'SOCLE_ORGANIGRAMME_LIRE' },
    { lien: '/administration/comptes', libelle: 'Comptes', permission: 'SOCLE_UTILISATEUR_LIRE' },
    { lien: '/administration/roles', libelle: 'Rôles', permission: 'SOCLE_ROLE_LIRE' },
    { lien: '/administration/journal', libelle: "Journal d'audit", permission: 'SOCLE_AUDIT_LIRE' },
  ].filter((e) => aPermission(e.permission))
  const uneDes = (codes: string[]) => codes.some(aPermission)
  const stock = [
    { lien: '/stock/demandes', libelle: 'Demandes de fournitures', permissions: ACCES_STOCK.demandes },
    { lien: '/stock/etat', libelle: 'État du stock', permissions: ACCES_STOCK.magasin },
    { lien: '/stock/dotations', libelle: 'Dotations', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/consignes', libelle: 'Gallons consignés', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/inventaires', libelle: 'Inventaires', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/articles', libelle: 'Catalogue', permissions: ACCES_STOCK.catalogue },
  ].filter((e) => uneDes(e.permissions))
  return (
    <div className="gabarit">
      <header className="entete">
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
        <div className="menu-marque">
          <img className="menu-logo" src="/logo/arca-simplifie.svg" alt="" width="44" height="44" />
          <div>
            <div className="menu-titre">ARCA Gestion</div>
            <div className="menu-sous-titre">Plateforme de gestion interne</div>
          </div>
        </div>
        <span className="menu-section">Général</span>
        <NavLink to="/" end>
          Accueil
        </NavLink>
        {stock.length > 0 && <span className="menu-section">Stock</span>}
        {stock.map((e) => (
          <NavLink key={e.lien} to={e.lien}>
            {e.libelle}
          </NavLink>
        ))}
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
