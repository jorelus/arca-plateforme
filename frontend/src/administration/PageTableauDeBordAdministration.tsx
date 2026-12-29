import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { Barres, Bloc, Chiffre, type LigneTdb, type ListeTdb, type Repartition } from '../composants/TableauDeBord.tsx'
import type { InterimVue } from '../rh/interims.ts'
import { LIBELLES_ACTION, type LigneJournal } from './types.ts'

interface Ligne extends LigneTdb {
  utilisateurId: number
}
type Liste = ListeTdb<Ligne>
interface Administrateur {
  utilisateurId: number
  nom: string
  roles: string
  totpActif: boolean
  derniereConnexion: string | null
}
export interface TableauDeBordAdministration {
  date: string
  actifs: number
  suspendus: number
  desactives: number
  verrouilles: Liste
  motsDePasseProvisoires: Liste
  jamaisConnectes: Liste
  dormants: Liste
  sansRole: Liste
  rolesAEcheance: Liste
  rolesARevoir?: Liste
  sansDossier?: Liste
  administrateurs: Administrateur[]
  titulairesParRole: Repartition[]
  parSource: Repartition[]
}
interface PageJournal {
  lignes: LigneJournal[]
  total: number
}

const SOURCES: Record<string, string> = { LOCAL: 'Mot de passe de la plateforme', AD: 'Active Directory' }

const fiche = (l: Ligne) => `/administration/comptes/${l.utilisateurId}`

/** Il y a sept jours, à l'heure d'Haïti, au format AAAA-MM-JJ. */
function ilYASeptJours(): string {
  return new Date(Date.now() - 7 * 86_400_000).toLocaleDateString('en-CA', { timeZone: 'America/Port-au-Prince' })
}

/** Dernières lignes du journal d'audit, pour l'adresse donnée. */
function ActiviteRecente({ url, titre, vide }: { url: string; titre: string; vide: string }) {
  const { donnees, erreur } = useDonnees<PageJournal>(url)
  return (
    <section className="tdb-bloc">
      <h2>
        {titre} {donnees && donnees.total > 0 && <span className="discret">({donnees.total})</span>}
      </h2>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees &&
        (donnees.lignes.length === 0 ? (
          <p className="discret">{vide}</p>
        ) : (
          <ul className="tdb-liste">
            {donnees.lignes.map((l) => (
              <li key={l.id}>
                <span className="discret">{dateHeureFr(l.horodatage)}</span> – {l.identifiant ?? '?'} :{' '}
                {LIBELLES_ACTION[l.action] ?? l.action}
                {l.resultat === 'ECHEC' && <span className="pastille pastille-sensible">échec</span>}
                {l.resume && <span className="discret"> – {l.resume}</span>}
              </li>
            ))}
          </ul>
        ))}
      <p className="tdb-pied">
        <Link to="/administration/journal">Ouvrir le journal d'audit</Link>
      </p>
    </section>
  )
}

/**
 * Agents qui ont un dossier du personnel mais pas encore de compte. Seuls le nombre et les noms sont
 * lus (RG-20 : l'administrateur ne voit pas le contenu des dossiers).
 */
function AgentsSansCompte() {
  const { donnees } = useDonnees<{ id: number; nom: string; prenom: string; direction: string | null }[]>(
    '/api/rh/comptes/agents-sans-compte',
  )
  if (!donnees) return null
  const liste: ListeTdb = {
    total: donnees.length,
    lignes: donnees.slice(0, 8).map((a) => ({ nom: `${a.prenom} ${a.nom}`, detail: a.direction })),
  }
  return (
    <Bloc
      titre="Agents sans compte"
      liste={liste}
      vide="Chaque agent du personnel a son compte."
      pied={
        liste.total > 0 && (
          <p className="tdb-pied">
            <Link to="/administration/comptes">Ouvrir un compte</Link>
          </p>
        )
      }
    />
  )
}

/** Agents partis (départ clôturé ou date passée) dont le compte n'est pas encore désactivé. */
function ComptesADesactiver() {
  const { donnees } = useDonnees<{ utilisateurId: number; nom: string; dateDepart: string }[]>('/api/rh/comptes/a-desactiver')
  if (!donnees) return null
  const liste: Liste = {
    total: donnees.length,
    lignes: donnees
      .slice(0, 8)
      .map((a) => ({ utilisateurId: a.utilisateurId, nom: a.nom, detail: `départ le ${dateFr(a.dateDepart)}` })),
  }
  return (
    <Bloc
      titre="Agents partis, compte à désactiver"
      liste={liste}
      vide="Aucun compte ouvert pour un agent parti."
      lien={fiche}
      pied={liste.total > 0 && <p className="tdb-pied discret">La désactivation retire aussi les rôles.</p>}
    />
  )
}

/** Intérims décidés par le DG ou le DGA, dont les accès restent à ouvrir. */
function InterimsAActiver() {
  const { donnees } = useDonnees<InterimVue[]>('/api/rh/interims')
  if (!donnees) return null
  const attente = donnees.filter((i) => i.peutActiver)
  const liste: ListeTdb = {
    total: attente.length,
    lignes: attente.slice(0, 8).map((i) => ({
      nom: i.remplacant ?? '',
      detail: `intérim de ${i.absent}, du ${dateFr(i.du)} au ${dateFr(i.au)}`,
    })),
  }
  return (
    <Bloc
      titre="Intérims : accès à ouvrir"
      liste={liste}
      vide="Aucun accès à ouvrir."
      lien={() => '/rh/interims'}
    />
  )
}

/** Accueil de l'administrateur système : comptes à surveiller, rôles, double authentification, journal. */
export default function PageTableauDeBordAdministration() {
  const { aPermission } = useAuth()
  const { donnees: t, erreur } = useDonnees<TableauDeBordAdministration>('/api/administration/tableau-de-bord')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!t) return <p>Chargement…</p>
  const gerer = aPermission('SOCLE_UTILISATEUR_GERER')
  const sans2fa = t.administrateurs.filter((a) => !a.totpActif).length
  const raccourcis = [
    { lien: '/administration/comptes', libelle: gerer ? 'Créer ou modifier un compte' : 'Comptes', permission: 'SOCLE_UTILISATEUR_LIRE' },
    { lien: '/administration/roles', libelle: 'Rôles et permissions', permission: 'SOCLE_ROLE_LIRE' },
    { lien: '/administration/organigramme', libelle: 'Organigramme', permission: 'SOCLE_ORGANIGRAMME_LIRE' },
    { lien: '/administration/journal', libelle: "Journal d'audit", permission: 'SOCLE_AUDIT_LIRE' },
  ].filter((r) => aPermission(r.permission))
  return (
    <section>
      <div className="titre-page">
        <h2>Administration du système</h2>
        <nav className="tdb-raccourcis" aria-label="Raccourcis de l'administration">
          {raccourcis.map((r) => (
            <Link key={r.lien} to={r.lien}>
              {r.libelle}
            </Link>
          ))}
        </nav>
      </div>
      <div className="tdb-chiffres">
        <Chiffre valeur={t.actifs} libelle="comptes actifs" lien="/administration/comptes" />
        <Chiffre valeur={t.verrouilles.total} libelle="comptes verrouillés" alerte />
        <Chiffre valeur={t.motsDePasseProvisoires.total} libelle="mots de passe provisoires non changés" alerte />
        <Chiffre valeur={sans2fa} libelle="administrateurs sans double authentification" alerte />
        <Chiffre valeur={t.rolesAEcheance.total} libelle="rôles qui expirent sous 30 jours" />
        <Chiffre valeur={t.suspendus} libelle="comptes suspendus" />
        <Chiffre valeur={t.desactives} libelle="comptes désactivés" />
      </div>
      <div className="tdb-grille">
        <Bloc
          titre="Comptes verrouillés"
          liste={t.verrouilles}
          vide="Aucun compte verrouillé."
          lien={fiche}
          pied={
            t.verrouilles.total > 0 &&
            gerer && <p className="tdb-pied discret">Déverrouiller depuis la fiche du compte.</p>
          }
        />
        <Bloc
          titre="Mots de passe provisoires non changés"
          liste={t.motsDePasseProvisoires}
          vide="Tous les agents ont choisi leur mot de passe."
          lien={fiche}
        />
        <section className="tdb-bloc">
          <h2>Double authentification des administrateurs</h2>
          {t.administrateurs.length === 0 ? (
            <p className="discret">Aucun titulaire d'un rôle à double authentification.</p>
          ) : (
            <ul className="tdb-liste">
              {t.administrateurs.map((a) => (
                <li key={a.utilisateurId}>
                  <Link to={`/administration/comptes/${a.utilisateurId}`}>{a.nom}</Link>{' '}
                  {a.totpActif ? (
                    <span className="pastille">configurée</span>
                  ) : (
                    <span className="pastille pastille-sensible">non configurée</span>
                  )}
                  <span className="discret">
                    {' '}
                    – {a.roles}
                    {a.derniereConnexion ? `, vu le ${dateHeureFr(a.derniereConnexion)}` : ', jamais connecté'}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
        {aPermission('SOCLE_ROLE_ATTRIBUER') && <InterimsAActiver />}
        {gerer && <ComptesADesactiver />}
        {t.rolesARevoir && (
          <Bloc
            titre="Rôles à revoir après une mutation"
            liste={t.rolesARevoir}
            vide="Aucune mutation à revoir."
            lien={fiche}
          />
        )}
        <Bloc
          titre="Rôles qui expirent sous 30 jours"
          liste={t.rolesAEcheance}
          vide="Aucun rôle n'arrive à échéance."
          lien={fiche}
        />
        {gerer && <AgentsSansCompte />}
        {t.sansDossier && (
          <Bloc
            titre="Comptes sans dossier du personnel"
            liste={t.sansDossier}
            vide="Chaque compte est relié à un dossier du personnel."
            lien={fiche}
            pied={
              t.sansDossier.total > 0 && (
                <p className="tdb-pied discret">À relier par la RH ; d'ici là, aucun nouveau rôle ne peut leur être donné.</p>
              )
            }
          />
        )}
        <Bloc titre="Comptes actifs sans rôle" liste={t.sansRole} vide="Chaque compte actif a au moins un rôle." lien={fiche} />
        <Bloc titre="Jamais connectés" liste={t.jamaisConnectes} vide="Tous les comptes actifs ont servi." lien={fiche} />
        <Bloc
          titre="Sans connexion depuis 90 jours"
          liste={t.dormants}
          vide="Aucun compte dormant."
          lien={fiche}
          pied={t.dormants.total > 0 && <p className="tdb-pied discret">À suspendre si l'agent a quitté l'ARCA.</p>}
        />
        <Barres titre="Titulaires par rôle" lignes={t.titulairesParRole} total={t.actifs} vide="Aucun rôle attribué." />
        <Barres
          titre="Mode de connexion"
          lignes={t.parSource.map((s) => ({ ...s, libelle: SOURCES[s.cle] ?? s.cle }))}
          total={t.actifs}
          vide="Aucun compte actif."
        />
        {aPermission('SOCLE_AUDIT_LIRE') && (
          <>
            <ActiviteRecente
              url={`/api/journal?action=ECHEC_CONNEXION&du=${ilYASeptJours()}&taille=5`}
              titre="Échecs de connexion (7 derniers jours)"
              vide="Aucun échec de connexion."
            />
            <ActiviteRecente url="/api/journal?taille=8" titre="Activité récente" vide="Le journal est vide." />
          </>
        )}
      </div>
    </section>
  )
}
