import { useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { api } from '../api/client.ts'
import type { EtatSession } from '../auth/types.ts'
import { messageErreur } from '../composants/outils.ts'
import Cloche from '../notifications/Cloche.tsx'
import { useAuth } from '../auth/useAuth.ts'
import { ACCES_AGREMENT } from '../agrement/acces.ts'
import { ACCES_PATRIMOINE } from '../patrimoine/acces.ts'
import { ACCES_RH } from '../rh/acces.ts'
import { ACCES_STOCK } from '../stock/acces.ts'

/** Gabarit commun (charte des maquettes) : menu bleu marine à gauche, barre blanche en haut, contenu. */
export default function Gabarit() {
  const { etat, deconnecter, aPermission, mettreAJour } = useAuth()
  const naviguer = useNavigate()
  const [erreurApercu, setErreurApercu] = useState<string | null>(null)
  const quitterApercu = async () => {
    setErreurApercu(null)
    try {
      const retour = await api.post<EtatSession>('/api/apercu/fin')
      mettreAJour(retour)
      naviguer('/administration/comptes')
    } catch (e) {
      setErreurApercu(messageErreur(e))
    }
  }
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
    { lien: '/stock/pieces-maintenance', libelle: 'Pièces de maintenance', permissions: ACCES_PATRIMOINE.pieces },
  ].filter((e) => uneDes(e.permissions))
  // « Mon dossier » et « Congés » sont ouverts à tous les agents ; le serveur filtre le reste.
  const rh = [
    { lien: '/rh', libelle: 'Tableau de bord', permissions: ACCES_RH.dossiers },
    { lien: '/rh/mon-dossier', libelle: 'Mon dossier', permissions: null },
    { lien: '/rh/conges', libelle: 'Congés', permissions: null },
    { lien: '/rh/personnel', libelle: 'Personnel', permissions: ACCES_RH.dossiers },
    { lien: '/rh/presences', libelle: 'Présences', permissions: ACCES_RH.presences },
    { lien: '/rh/modifications', libelle: 'Modifications à valider', permissions: ACCES_RH.validation },
    { lien: '/rh/conges/parametres', libelle: 'Paramètres des congés', permissions: ACCES_RH.parametres },
  ].filter((e) => e.permissions === null || uneDes(e.permissions))
  // « Mes biens » est ouvert à tous : chacun y voit ce qui lui est confié et signale un problème.
  const patrimoine = [
    { lien: '/patrimoine/mes-biens', libelle: 'Mes biens', permissions: null },
    { lien: '/patrimoine/biens', libelle: 'Biens', permissions: ACCES_PATRIMOINE.lire },
    { lien: '/patrimoine/interventions', libelle: "Demandes d'intervention", permissions: ACCES_PATRIMOINE.gerer },
    { lien: '/patrimoine/licences', libelle: 'Logiciels et licences', permissions: ACCES_PATRIMOINE.licences },
    { lien: '/patrimoine/echeances', libelle: 'Échéances', permissions: ACCES_PATRIMOINE.lire },
    { lien: '/patrimoine/parametres', libelle: 'Catégories et lieux', permissions: ACCES_PATRIMOINE.gerer },
  ].filter((e) => e.permissions === null || uneDes(e.permissions))
  return (
    <div className={etat.apercuPar ? 'gabarit en-apercu' : 'gabarit'}>
      <header className="entete">
        <span className="entete-utilisateur">
          <Cloche />
          <Link to="/profil" className="lien-profil">
            {etat.utilisateur?.nomComplet}
          </Link>
          <button className="bouton-icone" title="Se déconnecter" aria-label="Se déconnecter" onClick={() => deconnecter()}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
              strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
              <path d="M16 17l5-5-5-5" />
              <path d="M21 12H9" />
            </svg>
          </button>
        </span>
      </header>
      {etat.apercuPar && (
        <div className="bandeau-apercu" role="status">
          <span>
            Vous voyez la plateforme comme <strong>{etat.utilisateur?.nomComplet}</strong> ({etat.utilisateur?.identifiant}),
            en lecture seule. Toute modification est refusée.
          </span>
          <button onClick={quitterApercu}>Revenir à mon compte</button>
          {erreurApercu && <span className="alerte alerte-erreur">{erreurApercu}</span>}
        </div>
      )}
      <nav className="menu" aria-label="Menu principal">
        <div className="menu-marque">
          <img className="menu-logo" src="/logo/arca-simplifie.svg" alt="" width="44" height="44" />
          <div>
            <div className="menu-titre">SIGA</div>
            <div className="menu-sous-titre">Système intégré de gestion de l'ARCA</div>
          </div>
        </div>
        <span className="menu-section">Général</span>
        <NavLink to="/" end>
          Accueil
        </NavLink>
        <NavLink to="/organigramme">Organigramme de l'ARCA</NavLink>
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
        <span className="menu-section">Ressources humaines</span>
        {rh.map((e) => (
          <NavLink key={e.lien} to={e.lien} end>
            {e.libelle}
          </NavLink>
        ))}
        <span className="menu-section">Patrimoine</span>
        {patrimoine.map((e) => (
          <NavLink key={e.lien} to={e.lien} end>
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
