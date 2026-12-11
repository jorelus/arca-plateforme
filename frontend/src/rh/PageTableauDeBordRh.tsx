import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import { ACCES_RH } from './acces.ts'
import { LIBELLES_STATUT_EMPLOI, type StatutEmploi } from './types.ts'

interface Ligne {
  agentId: number | null
  nom: string
  detail: string | null
}
interface Liste {
  total: number
  lignes: Ligne[]
}
interface Repartition {
  cle: string
  libelle: string | null
  nombre: number
}
export interface TableauDeBordRh {
  date: string
  effectif: number
  departsEnCours: number
  parStatutEmploi: Repartition[]
  parSexe: Repartition[]
  parEntite: Repartition[]
  presencesSaisies: number
  enCongeAujourdhui: Liste
  congesAVenir: Liste
  demandesEnCours: number
  departs: Liste
  dossiersACompleter: Liste
  anniversaires: Liste
}

function Chiffre({ valeur, libelle, lien }: { valeur: number; libelle: string; lien?: string }) {
  const contenu = (
    <>
      <span className="tdb-valeur">{valeur}</span>
      <span className="tdb-libelle">{libelle}</span>
    </>
  )
  return lien ? (
    <Link className="tdb-chiffre" to={lien}>
      {contenu}
    </Link>
  ) : (
    <div className="tdb-chiffre">{contenu}</div>
  )
}

function Barres({ titre, lignes, total }: { titre: string; lignes: Repartition[]; total: number }) {
  const max = Math.max(1, ...lignes.map((l) => l.nombre))
  return (
    <section className="tdb-bloc">
      <h2>{titre}</h2>
      {lignes.length === 0 ? (
        <p className="discret">Aucun agent.</p>
      ) : (
        <table className="tdb-barres">
          <tbody>
            {lignes.map((l) => (
              <tr key={l.cle} title={`${l.libelle} : ${l.nombre} sur ${total}`}>
                <th scope="row">{l.libelle}</th>
                <td>
                  <span className="tdb-barre" style={{ width: `${(l.nombre / max) * 100}%` }} />
                </td>
                <td className="nombre">{l.nombre}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}

function Bloc({ titre, liste, vide }: { titre: string; liste: Liste; vide: string }) {
  return (
    <section className="tdb-bloc">
      <h2>
        {titre} {liste.total > 0 && <span className="discret">({liste.total})</span>}
      </h2>
      {liste.total === 0 ? (
        <p className="discret">{vide}</p>
      ) : (
        <ul className="tdb-liste">
          {liste.lignes.map((l, i) => (
            <li key={`${l.agentId}-${i}`}>
              {l.agentId ? <Link to={`/rh/personnel/${l.agentId}`}>{l.nom}</Link> : l.nom}
              {l.detail && <span className="discret"> – {l.detail}</span>}
            </li>
          ))}
          {liste.total > liste.lignes.length && (
            <li className="discret">et {liste.total - liste.lignes.length} autre(s)</li>
          )}
        </ul>
      )}
    </section>
  )
}

/** Accueil du module RH : effectif, absences du jour, congés, départs et dossiers à compléter. */
export default function PageTableauDeBordRh() {
  const { aPermission } = useAuth()
  const { donnees: t, erreur } = useDonnees<TableauDeBordRh>('/api/rh/tableau-de-bord')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!t) return <p>Chargement…</p>
  const presences = ACCES_RH.presences.some((p) => aPermission(p))
  const statuts = t.parStatutEmploi.map((r) => ({ ...r, libelle: LIBELLES_STATUT_EMPLOI[r.cle as StatutEmploi] }))
  return (
    <section>
      <div className="titre-page">
        <h2>Ressources humaines</h2>
        <Link to="/rh/personnel">Rechercher un dossier</Link>
      </div>
      <div className="tdb-chiffres">
        <Chiffre valeur={t.effectif} libelle="agents en activité" lien="/rh/personnel" />
        <Chiffre valeur={t.enCongeAujourdhui.total} libelle="en congé aujourd'hui" />
        <Chiffre
          valeur={Math.max(0, t.effectif - t.presencesSaisies - t.enCongeAujourdhui.total)}
          libelle="présences du jour non saisies"
          lien={presences ? '/rh/presences' : undefined}
        />
        <Chiffre valeur={t.demandesEnCours} libelle="demandes de congé en cours" lien="/rh/conges" />
        <Chiffre valeur={t.departsEnCours} libelle="départs en cours" />
        <Chiffre valeur={t.dossiersACompleter.total} libelle="dossiers à compléter" />
      </div>
      <div className="tdb-grille">
        <Bloc titre="En congé aujourd'hui" liste={t.enCongeAujourdhui} vide="Personne n'est en congé aujourd'hui." />
        <Bloc titre="Congés des 14 prochains jours" liste={t.congesAVenir} vide="Aucun départ en congé prévu." />
        <Bloc titre="Dossiers à compléter" liste={t.dossiersACompleter} vide="Tous les dossiers sont complets." />
        <Bloc titre="Départs en cours" liste={t.departs} vide="Aucun départ en cours." />
        <Barres titre="Effectif par statut d'emploi" lignes={statuts} total={t.effectif} />
        <Barres titre="Effectif par entité" lignes={t.parEntite} total={t.effectif} />
        <Barres titre="Femmes et hommes" lignes={t.parSexe} total={t.effectif} />
        <Bloc titre="Anniversaires du mois" liste={t.anniversaires} vide="Aucun anniversaire ce mois-ci." />
      </div>
    </section>
  )
}
