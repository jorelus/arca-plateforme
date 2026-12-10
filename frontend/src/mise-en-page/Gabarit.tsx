import { Link, NavLink, Outlet } from 'react-router-dom'
import Cloche from '../notifications/Cloche.tsx'
import { useAuth } from '../auth/useAuth.ts'
import { ACCES_AGREMENT } from '../agrement/acces.ts'
import { ACCES_STOCK } from '../stock/acces.ts'

/** Gabarit commun : en-tête, menu des modules et zone de contenu. */
export default function Gabarit() {
  const { etat, deconnecter, aPermission } = useAuth()
  const administration = [
    { lien: '/administration/organigramme', libelle: 'Organigramme', permission: 'SOCLE_ORGANIGRAMME_LIRE' },
    { lien: '/administration/comptes', libelle: 'Comptes', permission: 'SOCLE_UTILISATEUR_LIRE' },
    { lien: '/administration/roles', libelle: 'Rôles', permission: 'SOCLE_ROLE_LIRE' },
    { lien: '/administration/journal', libelle: "Journal d'audit", permission: 'SOCLE_AUDIT_LIRE' },
  ].filter((e) => aPermission(e.permission))
  const uneDes = (codes: string[]) => codes.some(aPermission)
  const agrement = [
    { lien: '/agrement/disponibilite', libelle: "Disponibilité d'un nom", permissions: ACCES_AGREMENT.disponibilite },
    { lien: '/agrement/compagnies', libelle: 'Compagnies', permissions: ACCES_AGREMENT.compagnies },
    { lien: '/agrement/certificats', libelle: 'Registre des certificats', permissions: ACCES_AGREMENT.registre },
    { lien: '/agrement/sysadec', libelle: 'Reprise SYSADEC', permissions: ACCES_AGREMENT.sysadec },
    { lien: '/agrement/site-web', libelle: 'Site web', permissions: ACCES_AGREMENT.siteWeb },
    { lien: '/agrement/parametres', libelle: 'Paramètres', permissions: ACCES_AGREMENT.parametres },
  ].filter((e) => uneDes(e.permissions))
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
        <img className="entete-logo" src="/logo/arca-simplifie.svg" alt="" width="36" height="36" />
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
        {agrement.length > 0 && <span className="menu-section">Certificats d'agrément</span>}
        {agrement.map((e) => (
          <NavLink key={e.lien} to={e.lien}>
            {e.libelle}
          </NavLink>
        ))}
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
