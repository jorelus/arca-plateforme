import { Link } from 'react-router-dom'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { Note, PastilleStatut } from './StatutEvaluation.tsx'
import { aFaire, type LigneEvaluation, type MesEvaluations } from './types.ts'

/** « Mes évaluations » : celles où je suis évalué et, pour un supérieur, celles que je mène. */
export default function PageEvaluations() {
  const { donnees, erreur } = useDonnees<MesEvaluations>('/api/evaluations/mes-evaluations')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p className="chargement">Chargement…</p>
  const attendues = new Set(aFaire(donnees, aujourdhuiIso()).map((l) => l.id))
  return (
    <section>
      <div className="titre-page">
        <h1>Mes évaluations</h1>
      </div>
      <p className="aide">
        Chaque agent est évalué une fois par an (décret du 17 mai 2005, art. 71) : il répond aux questions, son supérieur
        immédiat mène l'entretien et l'évalue, puis l'agent en prend connaissance et signe.
      </p>
      {donnees.aMener.length > 0 && (
        <>
          <h2>Mes subordonnés à évaluer</h2>
          <Tableau lignes={donnees.aMener} attendues={attendues} avecAgent />
        </>
      )}
      <h2>Mon évaluation</h2>
      {donnees.miennes.length === 0 ? (
        <div className="etat-vide">
          <strong>Aucune évaluation pour le moment</strong>
          <span className="discret">Vous serez prévenu quand la DRH ouvrira une campagne qui vous concerne.</span>
        </div>
      ) : (
        <Tableau lignes={donnees.miennes} attendues={attendues} />
      )}
    </section>
  )
}

/** Liste d'évaluations ; la colonne de l'agent ne sert qu'au supérieur. */
function Tableau({
  lignes,
  attendues,
  avecAgent = false,
}: {
  lignes: LigneEvaluation[]
  attendues: Set<number>
  avecAgent?: boolean
}) {
  return (
    <table className="tableau">
      <thead>
        <tr>
          {avecAgent && <th>Agent</th>}
          <th>Exercice</th>
          {!avecAgent && <th>Évaluateur</th>}
          <th>État</th>
          <th>Échéance</th>
          <th>Note</th>
          <th />
        </tr>
      </thead>
      <tbody>
        {lignes.map((l) => (
          <tr key={l.id}>
            {avecAgent && (
              <td>
                {l.agent} <span className="discret">{l.poste ?? l.matricule}</span>
              </td>
            )}
            <td>{l.exercice}</td>
            {!avecAgent && <td>{l.evaluateur ?? 'À désigner par la DRH'}</td>}
            <td>
              <PastilleStatut statut={l.statut} />
            </td>
            <td>{l.statut === 'CLOTUREE' ? '—' : dateFr(l.statut === 'A_REMPLIR' ? l.dateLimiteAgent : l.dateFin)}</td>
            <td>
              <Note note={l.note} />
            </td>
            <td>
              <Link to={`/evaluations/${l.id}`} aria-label={`Ouvrir l'évaluation de ${l.agent}, ${l.exercice}`}>
                {attendues.has(l.id) ? 'À faire' : 'Ouvrir'}
              </Link>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
