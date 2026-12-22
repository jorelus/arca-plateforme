import { Link, useParams } from 'react-router-dom'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { ECHELLE, ORDRE_RUBRIQUES, RUBRIQUES, mention, noteFr, type Evaluation, type QuestionPosee } from './types.ts'

function reponse(q: QuestionPosee, valeur: number | null, texte: string | null) {
  const v = valeur === null ? null : q.type === 'NOTE' ? String(valeur) : valeur === 1 ? 'Oui' : 'Non'
  return [v, texte].filter(Boolean).join(' : ') || '—'
}

/** Fiche individuelle d'évaluation imprimable (décret du 17 mai 2005, art. 71.2). */
export default function PageFicheEvaluation() {
  const { id } = useParams()
  const { donnees: e, erreur } = useDonnees<Evaluation>(`/api/evaluations/${id}`)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!e) return <p className="chargement">Chargement…</p>
  const r = e.resume
  return (
    <section>
      <div className="titre-page feuille-barre">
        <h1>Fiche d'évaluation</h1>
        <div className="barre-actions">
          <Link to={`/evaluations/${r.id}`}>← Évaluation</Link>
          <button onClick={() => window.print()}>Imprimer</button>
        </div>
      </div>
      <article className="feuille-conge" aria-label={`Fiche d'évaluation de ${r.agent}`}>
        <header className="feuille-entete">
          <img src="/logo/arca-simplifie.svg" alt="" width="56" height="56" />
          <div>
            <strong>Autorité de Régulation et de Contrôle des Assurances</strong>
            <span>Direction des ressources humaines</span>
          </div>
          <span className="feuille-numero">N° {r.id}</span>
        </header>
        <h2 className="feuille-titre">Fiche individuelle d'évaluation, exercice {r.exercice}</h2>
        <dl className="feuille-champs">
          <dt>Nom / Prénom</dt>
          <dd>
            {r.agent} <span className="discret">(matricule {r.matricule})</span>
          </dd>
          <dt>Fonction</dt>
          <dd>{r.poste ?? '—'}</dd>
          <dt>Direction / Service / Cellule</dt>
          <dd>{e.direction}</dd>
          <dt>Évaluateur</dt>
          <dd>{r.evaluateur ?? '—'}</dd>
          <dt>Entretien</dt>
          <dd>{dateFr(e.entretienLe) || '—'}</dd>
        </dl>
        {ORDRE_RUBRIQUES.filter((x) => e.questions.some((q) => q.rubrique === x)).map((rub) => (
          <table key={rub} className="eval-tableau">
            <thead>
              <tr>
                <th>{RUBRIQUES[rub].libelle}</th>
                <th>Agent</th>
                <th>Supérieur</th>
              </tr>
            </thead>
            <tbody>
              {e.questions
                .filter((q) => q.rubrique === rub)
                .map((q) => (
                  <tr key={q.id}>
                    <td>{q.libelle}</td>
                    <td>{q.repondant === 'SUPERIEUR' ? '' : reponse(q, q.agentValeur, q.agentTexte)}</td>
                    <td>{q.repondant === 'AGENT' ? '' : reponse(q, q.superieurValeur, q.superieurTexte)}</td>
                  </tr>
                ))}
            </tbody>
          </table>
        ))}
        <p className="feuille-trace">Notes : {ECHELLE.map((l, i) => `${i + 1} ${l.toLowerCase()}`).join(', ')}.</p>
        <div className="feuille-bloc">
          <p>
            <strong>Note moyenne du supérieur :</strong> {r.note === null ? '……' : `${noteFr(r.note)} / 5, ${mention(r.note).toLowerCase()}`}
          </p>
          <p className="texte-multiligne">
            <strong>Appréciation générale :</strong> {e.appreciation ?? '……'}
          </p>
          <p className="texte-multiligne">
            <strong>Objectifs pour la prochaine période :</strong> {e.objectifs ?? '……'}
          </p>
          <p className="texte-multiligne">
            <strong>Besoins de formation :</strong> {e.besoinsFormation ?? '……'}
          </p>
          {e.codeSignature ? (
            <p className="feuille-signature feuille-signee">
              Signé électroniquement par <strong>{e.signataire}</strong>, le {dateHeureFr(e.evalueLe)}. Code de vérification :{' '}
              <strong className="code-verification">{e.codeSignature}</strong>
            </p>
          ) : (
            <p className="feuille-signature">Signature du supérieur : </p>
          )}
        </div>
        <div className="feuille-bloc">
          <p className="texte-multiligne">
            <strong>Observations de l'agent :</strong> {e.observationsAgent ?? '……'}
          </p>
          {e.codeAgent ? (
            <p className="feuille-signature feuille-signee">
              Pris connaissance et signé électroniquement par <strong>{e.signataireAgent}</strong>, le{' '}
              {dateHeureFr(e.connaissanceLe)}. Code de vérification : <strong className="code-verification">{e.codeAgent}</strong>
            </p>
          ) : e.mentionDrh ? (
            <p>
              Constaté par la DRH le {dateFr(e.connaissanceLe)} : {e.mentionDrh}
            </p>
          ) : (
            <p className="feuille-signature">Signature de l'agent (a pris connaissance) : </p>
          )}
        </div>
      </article>
    </section>
  )
}
