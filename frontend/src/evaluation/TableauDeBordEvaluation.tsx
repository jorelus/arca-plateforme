import { Link } from 'react-router-dom'
import { Barres, Bloc, Chiffre } from '../composants/TableauDeBord.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { LIBELLES_STATUT, type AlerteNegative, type Campagne, type LigneEvaluation, type StatutEvaluation } from './types.ts'

/** Accueil du module Évaluation (DRH) : la campagne ouverte et les agents à suivre. */
export default function TableauDeBordEvaluation() {
  const { donnees: campagnes, erreur } = useDonnees<Campagne[]>('/api/evaluations/campagnes')
  const ouverte = campagnes?.find((c) => c.statut === 'OUVERTE')
  const { donnees: lignes } = useDonnees<LigneEvaluation[]>(ouverte ? `/api/evaluations/campagnes/${ouverte.id}/suivi` : null)
  const { donnees: alertes } = useDonnees<AlerteNegative[]>('/api/evaluations/alertes')
  if (erreur || !campagnes) return null
  const suivi = `/evaluations/campagnes/${ouverte?.id}`
  const nombre = (s: StatutEvaluation) => lignes?.filter((l) => l.statut === s).length ?? 0
  return (
    <section>
      <div className="titre-page">
        <h2>Évaluation du personnel</h2>
        <Link to="/evaluations/campagnes">Campagnes</Link>
      </div>
      {!ouverte ? (
        <p className="discret">Aucune campagne d'évaluation ouverte.</p>
      ) : (
        <div className="tdb-chiffres">
          <Chiffre valeur={lignes?.length ?? 0} libelle={`évaluations ${ouverte.libelleExercice} (fin le ${dateFr(ouverte.dateFin)})`} lien={suivi} />
          <Chiffre valeur={nombre('CLOTUREE')} libelle="clôturées" lien={suivi} />
          <Chiffre valeur={lignes?.filter((l) => l.evaluateurId === null).length ?? 0} libelle="sans évaluateur" lien={suivi} alerte />
        </div>
      )}
      <div className="tdb-grille">
        {ouverte && lignes && (
          <Barres
            titre="Avancement de la campagne"
            total={lignes.length}
            lignes={(Object.keys(LIBELLES_STATUT) as StatutEvaluation[]).map((s) => ({ cle: s, libelle: LIBELLES_STATUT[s], nombre: nombre(s) }))}
          />
        )}
        {alertes && alertes.length > 0 && (
          <Bloc
            titre="Résultats négatifs trois ans de suite"
            liste={{ total: alertes.length, lignes: alertes.map((a) => ({ nom: a.agent, detail: null, id: a.evaluationId })) }}
            vide=""
            lien={(l) => `/evaluations/${l.id}`}
            pied={<p className="tdb-pied discret">Décret du 17 mai 2005, art. 75 : reclassement ou licenciement possible.</p>}
          />
        )}
      </div>
    </section>
  )
}
