import type { ReactNode } from 'react'
import { Route, Routes } from 'react-router-dom'
import PageCompte from './administration/PageCompte.tsx'
import PageComptes from './administration/PageComptes.tsx'
import PageJournal from './administration/PageJournal.tsx'
import PageOrganigramme from './administration/PageOrganigramme.tsx'
import PageRoles from './administration/PageRoles.tsx'
import { ACCES_AGREMENT } from './agrement/acces.ts'
import PageCertificat from './agrement/PageCertificat.tsx'
import PageCertificats from './agrement/PageCertificats.tsx'
import PageCompagnie from './agrement/PageCompagnie.tsx'
import PageCompagnies from './agrement/PageCompagnies.tsx'
import PageDisponibilite from './agrement/PageDisponibilite.tsx'
import PageParametresAgrement from './agrement/PageParametres.tsx'
import PageSysadec from './agrement/PageSysadec.tsx'
import PageSiteWeb from './agrement/PageSiteWeb.tsx'
import AvertissementInactivite from './auth/AvertissementInactivite.tsx'
import PageConnexion from './auth/PageConnexion.tsx'
import { useAuth } from './auth/useAuth.ts'
import { ACCES_EVALUATION } from './evaluation/acces.ts'
import PageCampagne from './evaluation/PageCampagne.tsx'
import PageCampagnes from './evaluation/PageCampagnes.tsx'
import PageEvaluation from './evaluation/PageEvaluation.tsx'
import PageEvaluations from './evaluation/PageEvaluations.tsx'
import PageFicheEvaluation from './evaluation/PageFicheEvaluation.tsx'
import PageQuestionnaires from './evaluation/PageQuestionnaires.tsx'
import Gabarit from './mise-en-page/Gabarit.tsx'
import Accueil from './pages/Accueil.tsx'
import PageReception from './pages/PageReception.tsx'
import PageIntrouvable from './pages/PageIntrouvable.tsx'
import PageOrganigrammeArca from './organigramme/PageOrganigrammeArca.tsx'
import PageDelegationSignature from './delegation/PageDelegationSignature.tsx'
import PageProfil from './profil/PageProfil.tsx'
import { ACCES_PATRIMOINE } from './patrimoine/acces.ts'
import PageBien from './patrimoine/PageBien.tsx'
import PageBiens from './patrimoine/PageBiens.tsx'
import PageEcheances from './patrimoine/PageEcheances.tsx'
import PageEtiquettes from './patrimoine/PageEtiquettes.tsx'
import PageFacturesPatrimoine from './patrimoine/PageFacturesPatrimoine.tsx'
import PageImport from './patrimoine/PageImport.tsx'
import PageInterventions from './patrimoine/PageInterventions.tsx'
import PageLicences from './patrimoine/PageLicences.tsx'
import PageMesBiens from './patrimoine/PageMesBiens.tsx'
import PageParametresPatrimoine from './patrimoine/PageParametres.tsx'
import PagePiecesAServir from './patrimoine/PagePiecesAServir.tsx'
import { ACCES_RH } from './rh/acces.ts'
import PageConge from './rh/PageConge.tsx'
import PageConges from './rh/PageConges.tsx'
import PageInterims from './rh/PageInterims.tsx'
import PageFeuilleConge from './rh/PageFeuilleConge.tsx'
import PageDossier from './rh/PageDossier.tsx'
import PageMonDossier from './rh/PageMonDossier.tsx'
import PageParametresConges from './rh/PageParametresConges.tsx'
import PageRepriseSoldes from './rh/PageRepriseSoldes.tsx'
import PagePersonnel from './rh/PagePersonnel.tsx'
import PagePresences from './rh/PagePresences.tsx'
import PageTableauDeBordRh from './rh/PageTableauDeBordRh.tsx'
import PageBadge from './rh/PageBadge.tsx'
import PageModifications from './rh/DemandesModification.tsx'
import PageDemandesPret from './rh/PageDemandesPret.tsx'
import PageFormations from './rh/PageFormations.tsx'
import PagePostes from './rh/PagePostes.tsx'
import { ACCES_STOCK } from './stock/acces.ts'
import PageCatalogue from './stock/PageCatalogue.tsx'
import PageConsignes from './stock/PageConsignes.tsx'
import PageDemande from './stock/PageDemande.tsx'
import PageDemandes from './stock/PageDemandes.tsx'
import PageDotations from './stock/PageDotations.tsx'
import PageEtatStock from './stock/PageEtatStock.tsx'
import PageInventaire from './stock/PageInventaire.tsx'
import PageInventaires from './stock/PageInventaires.tsx'
import PageLivraisons from './stock/PageLivraisons.tsx'
import PageMouvements from './stock/PageMouvements.tsx'
import { ACCES_VEHICULES } from './vehicules/acces.ts'
import PageCarburant from './vehicules/PageCarburant.tsx'
import PageDemandesVehicule from './vehicules/PageDemandesVehicule.tsx'
import PageDemandeVehicule from './vehicules/PageDemandeVehicule.tsx'
import PageEcheancesVehicules from './vehicules/PageEcheancesVehicules.tsx'
import PageFactures from './vehicules/PageFactures.tsx'
import PageIncidents from './vehicules/PageIncidents.tsx'
import PageMesBons from './vehicules/PageMesBons.tsx'
import PageMesMissions from './vehicules/PageMesMissions.tsx'
import PageParametresVehicules from './vehicules/PageParametresVehicules.tsx'
import PageParc from './vehicules/PageParc.tsx'
import PagePermis from './vehicules/PagePermis.tsx'
import PageRapportVehicules from './vehicules/PageRapportVehicules.tsx'
import PageReparation from './vehicules/PageReparation.tsx'
import PageReparations from './vehicules/PageReparations.tsx'
import PageTableauDeBordVehicules from './vehicules/PageTableauDeBordVehicules.tsx'
import PageVehicule from './vehicules/PageVehicule.tsx'

/** Page réservée : sans l'une des permissions, elle n'existe pas (le serveur refuse de toute façon). */
function Reserve({ permission, children }: { permission: string | string[]; children: ReactNode }) {
  const { aPermission } = useAuth()
  const permissions = Array.isArray(permission) ? permission : [permission]
  return permissions.some(aPermission) ? children : <PageIntrouvable />
}

/**
 * Adresses de l'application. Sans session, seule la page de connexion s'affiche ; chaque page réservée exige sa
 * permission.
 */
export default function App() {
  const { etat, chargement } = useAuth()

  if (chargement) return <p className="chargement">Chargement…</p>
  if (!etat.connecte) return <PageConnexion />

  return (
    <>
      <AvertissementInactivite />
      <Routes>
        <Route element={<Gabarit />}>
          <Route index element={<Accueil />} />
          <Route path="organigramme" element={<PageOrganigrammeArca />} />
          <Route path="delegation-signature" element={<Reserve permission="SOCLE_SIGNATURE_LIRE"><PageDelegationSignature /></Reserve>} />
          <Route
            path="administration/organigramme"
            element={<Reserve permission="SOCLE_ORGANIGRAMME_LIRE"><PageOrganigramme /></Reserve>}
          />
          <Route
            path="administration/comptes"
            element={<Reserve permission="SOCLE_UTILISATEUR_LIRE"><PageComptes /></Reserve>}
          />
          <Route
            path="administration/comptes/:id"
            element={<Reserve permission="SOCLE_UTILISATEUR_LIRE"><PageCompte /></Reserve>}
          />
          <Route
            path="administration/roles"
            element={<Reserve permission="SOCLE_ROLE_LIRE"><PageRoles /></Reserve>}
          />
          <Route
            path="administration/journal"
            element={<Reserve permission="SOCLE_AUDIT_LIRE"><PageJournal /></Reserve>}
          />
          <Route path="agrement/disponibilite" element={<Reserve permission={ACCES_AGREMENT.disponibilite}><PageDisponibilite /></Reserve>} />
          <Route path="agrement/compagnies" element={<Reserve permission={ACCES_AGREMENT.compagnies}><PageCompagnies /></Reserve>} />
          <Route path="agrement/compagnies/:id" element={<Reserve permission={ACCES_AGREMENT.compagnies}><PageCompagnie /></Reserve>} />
          <Route path="agrement/certificats" element={<Reserve permission={ACCES_AGREMENT.registre}><PageCertificats /></Reserve>} />
          <Route path="agrement/certificats/:id" element={<Reserve permission={ACCES_AGREMENT.registre}><PageCertificat /></Reserve>} />
          <Route path="agrement/sysadec" element={<Reserve permission={ACCES_AGREMENT.sysadec}><PageSysadec /></Reserve>} />
          <Route path="agrement/site-web" element={<Reserve permission={ACCES_AGREMENT.siteWeb}><PageSiteWeb /></Reserve>} />
          <Route path="agrement/parametres" element={<Reserve permission={ACCES_AGREMENT.parametres}><PageParametresAgrement /></Reserve>} />
          <Route path="stock/demandes" element={<Reserve permission={ACCES_STOCK.demandes}><PageDemandes /></Reserve>} />
          <Route path="stock/demandes/:id" element={<Reserve permission={ACCES_STOCK.demandes}><PageDemande /></Reserve>} />
          <Route path="stock/etat" element={<Reserve permission={ACCES_STOCK.magasin}><PageEtatStock /></Reserve>} />
          <Route path="stock/livraisons" element={<Reserve permission={ACCES_STOCK.magasin}><PageLivraisons /></Reserve>} />
          <Route path="stock/mouvements" element={<Reserve permission={ACCES_STOCK.magasin}><PageMouvements /></Reserve>} />
          <Route path="stock/dotations" element={<Reserve permission={ACCES_STOCK.magasin}><PageDotations /></Reserve>} />
          <Route path="stock/consignes" element={<Reserve permission={ACCES_STOCK.magasin}><PageConsignes /></Reserve>} />
          <Route path="stock/inventaires" element={<Reserve permission={ACCES_STOCK.magasin}><PageInventaires /></Reserve>} />
          <Route path="stock/inventaires/:id" element={<Reserve permission={ACCES_STOCK.magasin}><PageInventaire /></Reserve>} />
          <Route path="stock/articles" element={<Reserve permission={ACCES_STOCK.catalogue}><PageCatalogue /></Reserve>} />
          <Route path="rh" element={<Reserve permission={ACCES_RH.dossiers}><PageTableauDeBordRh /></Reserve>} />
          <Route path="rh/modifications" element={<Reserve permission={ACCES_RH.validation}><PageModifications /></Reserve>} />
          <Route path="rh/demandes-pret" element={<Reserve permission={ACCES_RH.prets}><PageDemandesPret /></Reserve>} />
          <Route path="rh/postes" element={<PagePostes />} />
          <Route path="rh/formations" element={<Reserve permission={ACCES_RH.formations}><PageFormations /></Reserve>} />
          <Route path="rh/mon-dossier" element={<PageMonDossier />} />
          <Route path="rh/conges" element={<PageConges />} />
          <Route
            path="rh/soldes/reprise"
            element={<Reserve permission={ACCES_RH.reprise}><PageRepriseSoldes /></Reserve>}
          />
          <Route
            path="rh/conges/parametres"
            element={<Reserve permission={ACCES_RH.parametres}><PageParametresConges /></Reserve>}
          />
          <Route path="rh/conges/:id" element={<PageConge />} />
          <Route path="rh/conges/:id/feuille" element={<PageFeuilleConge />} />
          <Route path="rh/interims" element={<Reserve permission={ACCES_RH.interims}><PageInterims /></Reserve>} />
          <Route path="rh/personnel" element={<Reserve permission={ACCES_RH.dossiers}><PagePersonnel /></Reserve>} />
          <Route path="rh/personnel/:id" element={<Reserve permission={ACCES_RH.dossiers}><PageDossier /></Reserve>} />
          <Route path="rh/personnel/:id/badge" element={<Reserve permission={['RH_DOSSIER_GERER']}><PageBadge /></Reserve>} />
          <Route path="rh/presences" element={<Reserve permission={ACCES_RH.presences}><PagePresences /></Reserve>} />
          <Route path="evaluations" element={<PageEvaluations />} />
          <Route path="evaluations/campagnes" element={<Reserve permission={ACCES_EVALUATION.consulter}><PageCampagnes /></Reserve>} />
          <Route path="evaluations/campagnes/:id" element={<Reserve permission={ACCES_EVALUATION.consulter}><PageCampagne /></Reserve>} />
          <Route path="evaluations/questionnaires" element={<Reserve permission={ACCES_EVALUATION.consulter}><PageQuestionnaires /></Reserve>} />
          <Route path="evaluations/:id" element={<PageEvaluation />} />
          <Route path="evaluations/:id/fiche" element={<PageFicheEvaluation />} />
          <Route path="stock/pieces-maintenance" element={<Reserve permission={ACCES_PATRIMOINE.pieces}><PagePiecesAServir /></Reserve>} />
          <Route path="patrimoine/mes-biens" element={<PageMesBiens />} />
          <Route path="patrimoine/biens" element={<Reserve permission={ACCES_PATRIMOINE.lire}><PageBiens /></Reserve>} />
          <Route path="patrimoine/biens/:id" element={<Reserve permission={ACCES_PATRIMOINE.lire}><PageBien /></Reserve>} />
          <Route path="patrimoine/interventions" element={<Reserve permission={ACCES_PATRIMOINE.gerer}><PageInterventions /></Reserve>} />
          <Route path="patrimoine/licences" element={<Reserve permission={ACCES_PATRIMOINE.licences}><PageLicences /></Reserve>} />
          <Route path="patrimoine/factures" element={<Reserve permission={ACCES_PATRIMOINE.lire}><PageFacturesPatrimoine /></Reserve>} />
          <Route path="patrimoine/echeances" element={<Reserve permission={ACCES_PATRIMOINE.lire}><PageEcheances /></Reserve>} />
          <Route path="patrimoine/import" element={<Reserve permission={ACCES_PATRIMOINE.gerer}><PageImport /></Reserve>} />
          <Route path="patrimoine/etiquettes" element={<Reserve permission={ACCES_PATRIMOINE.gerer}><PageEtiquettes /></Reserve>} />
          <Route path="patrimoine/parametres" element={<Reserve permission={ACCES_PATRIMOINE.gerer}><PageParametresPatrimoine /></Reserve>} />
          <Route path="vehicules" element={<Reserve permission={ACCES_VEHICULES.parc}><PageTableauDeBordVehicules /></Reserve>} />
          <Route path="vehicules/mes-missions" element={<PageMesMissions />} />
          <Route path="vehicules/reparations" element={<PageReparations />} />
          <Route path="vehicules/reparations/:id" element={<PageReparation />} />
          {/* Ouvert à tous : le serveur ne donne que les bons de l'agent et de ses entités. */}
          <Route path="vehicules/mes-bons" element={<PageMesBons />} />
          <Route path="vehicules/demandes" element={<Reserve permission={ACCES_VEHICULES.demandes}><PageDemandesVehicule /></Reserve>} />
          {/* Le chauffeur ouvre aussi la fiche de sa mission : le serveur filtre. */}
          <Route path="vehicules/demandes/:id" element={<PageDemandeVehicule />} />
          <Route path="vehicules/parc" element={<Reserve permission={ACCES_VEHICULES.parc}><PageParc /></Reserve>} />
          <Route path="vehicules/parc/:id" element={<Reserve permission={ACCES_VEHICULES.parc}><PageVehicule /></Reserve>} />
          <Route path="vehicules/carburant" element={<Reserve permission={ACCES_VEHICULES.parc}><PageCarburant /></Reserve>} />
          <Route path="vehicules/echeances" element={<Reserve permission={ACCES_VEHICULES.parc}><PageEcheancesVehicules /></Reserve>} />
          <Route path="vehicules/factures" element={<Reserve permission={ACCES_VEHICULES.parc}><PageFactures /></Reserve>} />
          <Route path="vehicules/incidents" element={<Reserve permission={ACCES_VEHICULES.parc}><PageIncidents /></Reserve>} />
          <Route path="vehicules/permis" element={<Reserve permission={ACCES_VEHICULES.parc}><PagePermis /></Reserve>} />
          <Route path="vehicules/rapport" element={<Reserve permission={ACCES_VEHICULES.parc}><PageRapportVehicules /></Reserve>} />
          <Route path="vehicules/parametres" element={<Reserve permission={ACCES_VEHICULES.parc}><PageParametresVehicules /></Reserve>} />
          <Route path="receptions/:objet/:id" element={<PageReception />} />
          <Route path="profil" element={<PageProfil />} />
          <Route path="*" element={<PageIntrouvable />} />
        </Route>
      </Routes>
    </>
  )
}
