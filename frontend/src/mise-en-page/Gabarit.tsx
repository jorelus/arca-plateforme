import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { api } from '../api/client.ts'
import type { EtatSession } from '../auth/types.ts'
import { messageErreur } from '../composants/outils.ts'
import Cloche from '../notifications/Cloche.tsx'
import { useAuth } from '../auth/useAuth.ts'
import { ACCES_AGREMENT } from '../agrement/acces.ts'
import { ACCES_EVALUATION } from '../evaluation/acces.ts'
import { ACCES_PATRIMOINE } from '../patrimoine/acces.ts'
import { ACCES_RH } from '../rh/acces.ts'
import { ACCES_STOCK } from '../stock/acces.ts'
import { ACCES_VEHICULES, useAccesVehicules } from '../vehicules/acces.ts'

/** Largeur sous laquelle le menu devient un tiroir (téléphone, tablette) ; même valeur que dans index.css. */
const REQUETE_ECRAN_ETROIT = '(max-width: 1023px)'
const CLE_MENU_REDUIT = 'siga.menuReduit'

function ecranEtroit() {
  return typeof window.matchMedia === 'function' && window.matchMedia(REQUETE_ECRAN_ETROIT).matches
}

/** Choix du menu réduit gardé dans ce navigateur ; menu complet si le stockage est indisponible. */
function lireMenuReduit() {
  try {
    return window.localStorage.getItem(CLE_MENU_REDUIT) === '1'
  } catch {
    return false
  }
}

/**
 * Gabarit commun (charte des maquettes) : menu bleu marine à gauche, barre blanche en haut, contenu.
 * Le menu et la barre restent en place quand la page défile. Sur ordinateur, le bouton ☰ masque ou
 * réaffiche le menu (choix gardé sur l'appareil) ; sur téléphone et tablette, il ouvre le menu en tiroir.
 */
export default function Gabarit() {
  const { etat, deconnecter, aPermission, mettreAJour } = useAuth()
  const naviguer = useNavigate()
  const [menuReduit, setMenuReduit] = useState(lireMenuReduit)
  const [tiroirOuvert, setTiroirOuvert] = useState(false)
  // Demandes de modification de dossier en attente : compteur à côté de l'entrée du menu.
  const { pathname } = useLocation()
  const valideRh = ACCES_RH.validation.some((p) => aPermission(p))
  const [aValider, setAValider] = useState(0)
  useEffect(() => {
    if (!valideRh) return
    let annule = false
    api
      .get<unknown[]>('/api/rh/demandes-modification')
      .then((l) => !annule && setAValider(Array.isArray(l) ? l.length : 0))
      .catch(() => undefined)
    return () => {
      annule = true
    }
  }, [valideRh, pathname])
  useEffect(() => {
    if (!tiroirOuvert) return
    const surTouche = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setTiroirOuvert(false)
    }
    window.addEventListener('keydown', surTouche)
    return () => window.removeEventListener('keydown', surTouche)
  }, [tiroirOuvert])
  // Petit écran : ouvre ou ferme le tiroir. Grand écran : réduit ou rétablit le menu, et garde ce choix.
  const basculerMenu = () => {
    if (ecranEtroit()) {
      setTiroirOuvert((o) => !o)
      return
    }
    const reduit = !menuReduit
    setMenuReduit(reduit)
    try {
      window.localStorage.setItem(CLE_MENU_REDUIT, reduit ? '1' : '0')
    } catch {
      // stockage indisponible (navigation privée) : le choix vaut pour la session.
    }
  }
  const menuVisible = ecranEtroit() ? tiroirOuvert : !menuReduit
  const [erreurApercu, setErreurApercu] = useState<string | null>(null)
  // Quitte l'aperçu et revient à la liste des comptes.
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
    { lien: '/rh/interims', libelle: 'Intérims', permission: 'SOCLE_ROLE_ATTRIBUER' },
    { lien: '/administration/journal', libelle: "Journal d'audit", permission: 'SOCLE_AUDIT_LIRE' },
  ].filter((e) => aPermission(e.permission))
  // Une entrée du menu s'affiche si l'agent a au moins une des permissions de la page.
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
    { lien: '/stock/livraisons', libelle: 'Livraisons et factures', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/dotations', libelle: 'Dotations', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/consignes', libelle: 'Gallons consignés', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/inventaires', libelle: 'Inventaires', permissions: ['STOCK_GERER', 'STOCK_CONSULTER'] },
    { lien: '/stock/articles', libelle: 'Catalogue', permissions: ACCES_STOCK.catalogue },
    { lien: '/stock/pieces-maintenance', libelle: 'Pièces de maintenance', permissions: ACCES_PATRIMOINE.pieces },
  ].filter((e) => uneDes(e.permissions))
  // « Mon dossier », « Congés » et « Postes » sont ouverts à tous les agents ; le serveur filtre le reste.
  const rh = [
    { lien: '/rh/mon-dossier', libelle: 'Mon dossier', permissions: null },
    { lien: '/rh/conges', libelle: 'Congés', permissions: null },
    { lien: '/rh/personnel', libelle: 'Personnel', permissions: ACCES_RH.dossiers },
    // Tout le personnel voit les postes vacants (décret du 17 mai 2005, art. 34) ; le reste suit les droits.
    { lien: '/rh/postes', libelle: 'Postes', permissions: null },
    { lien: '/rh/formations', libelle: 'Plan de formation', permissions: ACCES_RH.formations },
    { lien: '/rh/presences', libelle: 'Présences', permissions: ACCES_RH.presences },
    { lien: '/rh/modifications', libelle: 'Modifications à valider', permissions: ACCES_RH.validation },
    { lien: '/rh/demandes-pret', libelle: 'Prêts à décider', permissions: ACCES_RH.prets },
    // L'administrateur, qui ouvre les accès, a la même page dans son menu.
    { lien: '/rh/interims', libelle: 'Intérims', permissions: aPermission('SOCLE_ROLE_ATTRIBUER') ? [] : ACCES_RH.interims },
    { lien: '/rh/conges/parametres', libelle: 'Paramètres des congés', permissions: ACCES_RH.parametres },
    { lien: '/rh/soldes/reprise', libelle: 'Reprise des soldes', permissions: ACCES_RH.reprise },
  ].filter((e) => e.permissions === null || uneDes(e.permissions))
  // « Mes évaluations » est ouvert à tous : l'agent y répond, le supérieur y évalue ses subordonnés.
  const evaluation = [
    { lien: '/evaluations', libelle: 'Mes évaluations', permissions: null },
    { lien: '/evaluations/campagnes', libelle: 'Campagnes', permissions: ACCES_EVALUATION.consulter },
    { lien: '/evaluations/questionnaires', libelle: 'Questionnaires', permissions: ACCES_EVALUATION.consulter },
  ].filter((e) => e.permissions === null || uneDes(e.permissions))
  // « Mes biens » est ouvert à tous : chacun y voit ce qui lui est confié et signale un problème.
  const patrimoine = [
    { lien: '/patrimoine/mes-biens', libelle: 'Mes biens', permissions: null },
    { lien: '/patrimoine/biens', libelle: 'Biens', permissions: ACCES_PATRIMOINE.lire },
    { lien: '/patrimoine/interventions', libelle: "Demandes d'intervention", permissions: ACCES_PATRIMOINE.gerer },
    { lien: '/patrimoine/licences', libelle: 'Logiciels et licences', permissions: ACCES_PATRIMOINE.licences },
    { lien: '/patrimoine/factures', libelle: 'Factures', permissions: ACCES_PATRIMOINE.lire },
    { lien: '/patrimoine/echeances', libelle: 'Échéances', permissions: ACCES_PATRIMOINE.lire },
    { lien: '/patrimoine/parametres', libelle: 'Catégories et lieux', permissions: ACCES_PATRIMOINE.gerer },
  ].filter((e) => e.permissions === null || uneDes(e.permissions))
  // Tous les directeurs valident des demandes, mais seul celui dont relève la logistique voit le parc.
  const parc = useAccesVehicules()
  const vehicules = [
    { lien: '/vehicules', libelle: 'Tableau de bord', visible: parc.consulter || parc.serviceDuParc != null },
    { lien: '/vehicules/mes-missions', libelle: 'Mes missions', visible: true },
    { lien: '/vehicules/reparations', libelle: 'Réparations', visible: true },
    { lien: '/vehicules/mes-bons', libelle: 'Bons de carburant', visible: uneDes(ACCES_VEHICULES.mesBons) },
    { lien: '/vehicules/demandes', libelle: 'Demandes de véhicule', visible: uneDes(ACCES_VEHICULES.demandes) },
    { lien: '/vehicules/parc', libelle: 'Parc de véhicules', visible: parc.consulter },
    { lien: '/vehicules/carburant', libelle: 'Bons et carburant', visible: parc.consulter },
    { lien: '/vehicules/factures', libelle: 'Factures', visible: parc.consulter },
    { lien: '/vehicules/echeances', libelle: 'Échéances des véhicules', visible: parc.consulter },
    { lien: '/vehicules/incidents', libelle: 'Accidents et pannes', visible: parc.consulter },
    { lien: '/vehicules/permis', libelle: 'Permis des chauffeurs', visible: parc.consulter },
    { lien: '/vehicules/rapport', libelle: 'Rapport des véhicules', visible: parc.consulter },
    { lien: '/vehicules/parametres', libelle: 'Paramètres des véhicules', visible: parc.gerer || parc.diriger === true },
  ].filter((e) => e.visible)
  return (
    <div
      className={['gabarit', etat.apercuPar && 'en-apercu', menuReduit && 'menu-reduit', tiroirOuvert && 'tiroir-ouvert']
        .filter(Boolean)
        .join(' ')}
    >
      <header className="entete">
        <button
          className="bouton-icone bouton-menu"
          title={menuVisible ? 'Masquer le menu' : 'Afficher le menu'}
          aria-label={menuVisible ? 'Masquer le menu' : 'Afficher le menu'}
          aria-expanded={menuVisible}
          aria-controls="menu-principal"
          onClick={basculerMenu}
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
            strokeLinecap="round" aria-hidden="true">
            <path d="M4 6h16M4 12h16M4 18h16" />
          </svg>
        </button>
        <span className="entete-titre">SIGA</span>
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
      {tiroirOuvert && <div className="voile-menu" aria-hidden="true" onClick={() => setTiroirOuvert(false)} />}
      <nav
        className="menu"
        id="menu-principal"
        aria-label="Menu principal"
        // Le tiroir se referme dès qu'on choisit une page.
        onClick={(e) => {
          if ((e.target as HTMLElement).closest('a')) setTiroirOuvert(false)
        }}
      >
        <div className="menu-marque">
          <img className="menu-logo" src="/logo/arca-simplifie.svg" alt="" width="44" height="44" />
          <div>
            <div className="menu-titre">SIGA</div>
            <div className="menu-sous-titre">Système intégré de gestion de l'ARCA</div>
          </div>
          <button className="fermer fermer-menu" aria-label="Fermer le menu" onClick={() => setTiroirOuvert(false)}>
            ×
          </button>
        </div>
        <span className="menu-section">Général</span>
        <NavLink to="/" end>
          Accueil
        </NavLink>
        <NavLink to="/organigramme">Organigramme de l'ARCA</NavLink>
        {aPermission('SOCLE_SIGNATURE_LIRE') && <NavLink to="/delegation-signature">Délégation de signature</NavLink>}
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
            {e.lien === '/rh/modifications' && aValider > 0 && (
              <span className="menu-compteur" aria-label={`${aValider} en attente`}>
                {aValider}
              </span>
            )}
          </NavLink>
        ))}
        <span className="menu-section">Évaluation du personnel</span>
        {evaluation.map((e) => (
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
        <span className="menu-section">Véhicules</span>
        {vehicules.map((e) => (
          <NavLink key={e.lien} to={e.lien} end={e.lien === '/vehicules'}>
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
