import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import { Barres, Bloc as BlocTdb, Chiffre, type LigneTdb, type ListeTdb, type Repartition } from '../composants/TableauDeBord.tsx'
import { ACCES_RH } from './acces.ts'
import { totaux, type TableauPostes } from './postes.ts'
import { LIBELLES_STATUT_EMPLOI, type StatutEmploi } from './types.ts'

interface Ligne extends LigneTdb {
  agentId: number | null
}
type Liste = ListeTdb<Ligne>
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
  echeances?: Liste
  comptesSansDossier?: Liste
}

function Bloc({ titre, liste, vide, pied }: { titre: string; liste: Liste; vide: string; pied?: ReactNode }) {
  return (
    <BlocTdb titre={titre} liste={liste} vide={vide} lien={(l) => (l.agentId ? `/rh/personnel/${l.agentId}` : null)} pied={pied} />
  )
}

/** Accueil du module RH : effectif, absences du jour, congés, départs et dossiers à compléter. */
export default function PageTableauDeBordRh() {
  const { aPermission } = useAuth()
  const { donnees: t, erreur } = useDonnees<TableauDeBordRh>('/api/rh/tableau-de-bord')
  const { donnees: postes } = useDonnees<TableauPostes>(aPermission('RH_POSTE_CONSULTER') ? '/api/rh/postes' : null)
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
        {postes && <Chiffre valeur={totaux(postes.lignes).vacants} libelle="places vacantes" lien="/rh/postes" />}
        <Chiffre valeur={t.dossiersACompleter.total} libelle="dossiers à compléter" />
      </div>
      <div className="tdb-grille">
        <Bloc titre="En congé aujourd'hui" liste={t.enCongeAujourdhui} vide="Personne n'est en congé aujourd'hui." />
        <Bloc titre="Congés des 14 prochains jours" liste={t.congesAVenir} vide="Aucun départ en congé prévu." />
        {t.echeances && (
          <Bloc titre="Échéances à suivre" liste={t.echeances} vide="Aucun contrat, stage, détachement ou départ à la retraite n'arrive à terme." />
        )}
        <Bloc titre="Dossiers à compléter" liste={t.dossiersACompleter} vide="Tous les dossiers sont complets." />
        {t.comptesSansDossier && (
          <Bloc
            titre="Comptes sans dossier du personnel"
            liste={t.comptesSansDossier}
            vide="Chaque compte est relié à un dossier."
            pied={
              t.comptesSansDossier.total > 0 && (
                <p className="tdb-pied discret">
                  Enregistrez le dossier de l'agent, puis reliez-le à son compte depuis ce dossier.
                </p>
              )
            }
          />
        )}
        <Bloc titre="Départs en cours" liste={t.departs} vide="Aucun départ en cours." />
        <Barres titre="Effectif par statut d'emploi" lignes={statuts} total={t.effectif} />
        <Barres titre="Effectif par entité" lignes={t.parEntite} total={t.effectif} />
        <Barres titre="Femmes et hommes" lignes={t.parSexe} total={t.effectif} />
        <Bloc titre="Anniversaires du mois" liste={t.anniversaires} vide="Aucun anniversaire ce mois-ci." />
      </div>
    </section>
  )
}
