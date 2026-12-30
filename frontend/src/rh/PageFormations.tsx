import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { DecisionSurPapier } from './DecisionPapier.tsx'
import { decisionDe } from './decisionPapier.ts'
import { DialogueFormation, DialoguePlan, type EtapeFormation, type EtapePlan } from './EtapesFormation.tsx'
import { montantGourdes } from './formats.ts'
import FormulaireFormation from './FormulaireFormation.tsx'
import {
  ecartee,
  LIBELLES_ETAT_FORMATION,
  LIBELLES_ETAT_PLAN,
  periode,
  totauxPlan,
  type BesoinReleve,
  type EtatFormation,
  type EtatPlan,
  type ExercicePlan,
  type FormationPrevue,
  type PlanFormation,
} from './planFormation.ts'

const PASTILLES: Record<EtatFormation, string> = {
  PROPOSEE: 'pastille-attente',
  RETENUE: 'pastille-bleue',
  ECARTEE: 'pastille-grise',
  APPROUVEE: 'pastille-verte',
  REALISEE: 'pastille-verte',
  ANNULEE: 'pastille-brique',
}

const PASTILLES_PLAN: Record<EtatPlan, string> = {
  PREPARATION: 'pastille-bleue',
  SOUMIS: 'pastille-attente',
  APPROUVE: 'pastille-verte',
}

type Fenetre =
  | { quoi: 'saisir'; formation: FormationPrevue | null; besoin: BesoinReleve | null }
  | { quoi: 'besoins' }
  | { quoi: 'plan'; etape: EtapePlan }
  | { quoi: 'formation'; etape: EtapeFormation; formation: FormationPrevue }

/** Plan de formation d'un exercice : la direction propose, la RH compose, le DG approuve, la RH suit. */
export default function PageFormations() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const { donnees: exercices, erreur: erreurExercices } = useDonnees<ExercicePlan[]>('/api/rh/plans-formation')
  const choisi = Number(params.get('exercice')) || exercices?.find((e) => e.courant)?.exercice
  const { donnees, erreur, recharger } = useDonnees<PlanFormation>(choisi ? `/api/rh/plans-formation/${choisi}` : null)
  // Au changement d'exercice, l'ancien plan ne reste pas affiché sous le nouveau titre.
  const plan = donnees?.exercice === choisi ? donnees : null
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [avecEcartees, setAvecEcartees] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)

  const fermer = () => setFenetre(null)
  const fait = (texte: string) => {
    fermer()
    setEchec(null)
    setMessage(texte)
    recharger()
  }
  const agir = async (url: string, corps: object, texte: string) => {
    try {
      await api.post(url, corps)
      fait(texte)
    } catch (ex) {
      setMessage(null)
      setEchec(messageErreur(ex))
    }
  }
  const panne = erreurExercices ?? erreur ?? echec
  const ecartees = plan?.formations.filter(ecartee).length ?? 0
  const lignes = plan?.formations.filter((f) => avecEcartees || !ecartee(f)) ?? []
  const totaux = totauxPlan(plan?.formations ?? [])

  return (
    <section>
      <div className="titre-page">
        <h1>Plan de formation</h1>
        <div className="barre-actions">
          <select
            aria-label="Exercice"
            value={choisi ?? ''}
            onChange={(e) => {
              setMessage(null)
              setEchec(null)
              setParams({ exercice: e.target.value })
            }}
          >
            {exercices?.map((e) => (
              <option key={e.exercice} value={e.exercice}>
                Exercice {e.libelle}
                {e.courant && ' (en cours)'}
              </option>
            ))}
          </select>
          <button className="secondaire" disabled={!plan} onClick={() => window.print()}>
            Imprimer
          </button>
          {plan?.actions.proposer && (
            <button onClick={() => setFenetre({ quoi: 'saisir', formation: null, besoin: null })}>Proposer une formation</button>
          )}
        </div>
      </div>
      <p className="discret masque-impression">
        Formations à venir pour les besoins du service. La direction propose, la RH compose le plan, la Direction générale
        l'approuve. Une formation à titre personnel passe par une mise en disponibilité (décret du 17 mai 2005, art. 119).
      </p>
      {message && <p className="alerte alerte-succes masque-impression">{message}</p>}
      {panne && (
        <p className="alerte alerte-erreur" role="alert">
          {panne}
        </p>
      )}
      {!plan && !panne && <p>Chargement…</p>}
      {plan && (
        <>
          <EtatDuPlan
            plan={plan}
            onEtape={(etape) => setFenetre({ quoi: 'plan', etape })}
            onReserver={(oui) =>
              agir(
                `/api/rh/plans-formation/${plan.exercice}/reserve`,
                { reserver: oui },
                oui ? 'Plan réservé.' : 'Plan rendu.',
              )
            }
          />
          <div className="barre-actions masque-impression">
            {plan.actions.proposer && (
              <button className="secondaire" onClick={() => setFenetre({ quoi: 'besoins' })}>
                Besoins notés dans les évaluations
              </button>
            )}
            {ecartees > 0 && (
              <button className="secondaire" aria-pressed={avecEcartees} onClick={() => setAvecEcartees(!avecEcartees)}>
                {avecEcartees ? 'Masquer' : 'Afficher'} les formations écartées ou annulées ({ecartees})
              </button>
            )}
          </div>
          {lignes.length === 0 ? (
            <div className="etat-vide">
              <strong>Aucune formation au plan {plan.libelle}.</strong>
              {plan.actions.proposer && <span className="discret">Proposez la première formation dont votre service a besoin.</span>}
            </div>
          ) : (
            <table className="tableau tableau-rapport tableau-formations">
              <thead>
                <tr>
                  <th>Formation</th>
                  <th>Période et lieu</th>
                  <th>Agents</th>
                  <th className="nombre">Coût estimé</th>
                  <th>État</th>
                </tr>
              </thead>
              <tbody>
                {lignes.map((f) => (
                  <LigneFormation
                    key={f.id}
                    formation={f}
                    onEtape={(etape) => setFenetre({ quoi: 'formation', etape, formation: f })}
                    onModifier={() => setFenetre({ quoi: 'saisir', formation: f, besoin: null })}
                    onRetenir={() => agir(`/api/rh/formations-prevues/${f.id}/retenue`, {}, `Formation retenue : ${f.intitule}.`)}
                  />
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th colSpan={2}>
                    Total du plan, sans les propositions à étudier : {totaux.nombre} formation{totaux.nombre > 1 && 's'}
                  </th>
                  <th>
                    {totaux.agents} agent{totaux.agents > 1 && 's'}
                  </th>
                  <th className="nombre">{montantGourdes(totaux.cout)}</th>
                  <th>{totaux.sansCout > 0 && `${totaux.sansCout} coût${totaux.sansCout > 1 ? 's' : ''} à estimer`}</th>
                </tr>
              </tfoot>
            </table>
          )}
          {fenetre?.quoi === 'saisir' && (
            <FormulaireFormation plan={plan} formation={fenetre.formation} besoin={fenetre.besoin} onFermer={fermer} onFait={fait} />
          )}
          {fenetre?.quoi === 'besoins' && (
            <Besoins
              exercice={plan.exercice}
              lireLesEvaluations={aPermission('EVALUATION_CONSULTER')}
              onFermer={fermer}
              onProposer={(besoin) => setFenetre({ quoi: 'saisir', formation: null, besoin })}
            />
          )}
          {fenetre?.quoi === 'plan' && <DialoguePlan plan={plan} quoi={fenetre.etape} onFermer={fermer} onFait={fait} />}
          {fenetre?.quoi === 'formation' && (
            <DialogueFormation plan={plan} formation={fenetre.formation} quoi={fenetre.etape} onFermer={fermer} onFait={fait} />
          )}
        </>
      )}
    </section>
  )
}

/** Où en est le plan, qui a décidé, et ce que la personne connectée peut en faire. */
function EtatDuPlan({
  plan: p,
  onEtape,
  onReserver,
}: {
  plan: PlanFormation
  onEtape: (etape: EtapePlan) => void
  onReserver: (oui: boolean) => void
}) {
  const a = p.actions
  const complement = p.etat === 'PREPARATION' && p.formations.some((f) => f.etat === 'APPROUVEE' || f.etat === 'REALISEE')
  return (
    <article className="carte-demande" aria-label="État du plan">
      <header className="carte-demande-entete">
        <h2>
          Plan {p.libelle}
          <span className={`pastille ${PASTILLES_PLAN[p.etat]}`}>
            {complement
              ? 'Complément en préparation'
              : p.reservePar && p.etat === 'SOUMIS'
                ? `Réservé au DG : ${p.reservePar}`
                : LIBELLES_ETAT_PLAN[p.etat]}
          </span>
        </h2>
      </header>
      <dl className="details-demande-poste">
        {p.soumisLe && (
          <>
            <dt>Soumis par la RH</dt>
            <dd>
              {p.soumisPar}, le {dateHeureFr(p.soumisLe)}
            </dd>
          </>
        )}
        {p.decideLe && p.etat !== 'SOUMIS' && (
          <>
            <dt>{p.decideA && decisionDe(p.decideA)}</dt>
            <dd>
              {p.motifRenvoi ? `Plan renvoyé à la RH : ${p.motifRenvoi}` : 'Plan approuvé'}
              <div className="discret">
                {p.papier ? (
                  <DecisionSurPapier papier={p.papier} url={`/api/rh/plans-formation/${p.exercice}`} />
                ) : (
                  <>
                    {p.decidePar}, le {dateHeureFr(p.decideLe)}
                  </>
                )}
              </div>
            </dd>
          </>
        )}
        <dt>Envoi à l'OMRH</dt>
        <dd>{p.omrhLe ? `Le ${dateFr(p.omrhLe)}${p.omrhReference ? `, référence ${p.omrhReference}` : ''}` : 'Pas encore noté'}</dd>
      </dl>
      <div className="actions masque-impression">
        {a.transmettre && (
          <button className="lien" onClick={() => onEtape('omrh')}>
            {p.omrhLe ? "Corriger l'envoi à l'OMRH" : "Noter l'envoi à l'OMRH"}
          </button>
        )}
        {a.soumettre && <button onClick={() => onEtape('soumettre')}>Soumettre à la Direction générale</button>}
        {(a.reserver || a.leverReserve) && (
          <button className="lien" onClick={() => onReserver(a.reserver)}>
            {a.reserver ? 'Me réserver le plan' : 'Ne plus me le réserver'}
          </button>
        )}
        {a.decider && (
          <>
            <button className="secondaire bouton-danger" onClick={() => onEtape('renvoyer')}>
              Renvoyer à la RH
            </button>
            <button onClick={() => onEtape('approuver')}>Approuver le plan</button>
          </>
        )}
        {a.papier && <button onClick={() => onEtape('papier')}>Enregistrer la décision signée sur papier</button>}
        {a.reviser && (
          <button className="lien" onClick={() => onEtape('reviser')}>
            Revenir sur l'approbation du DGA
          </button>
        )}
      </div>
    </article>
  )
}

/** Une formation du plan ; une simple proposition ne s'imprime pas. */
function LigneFormation({
  formation: f,
  onEtape,
  onModifier,
  onRetenir,
}: {
  formation: FormationPrevue
  onEtape: (etape: EtapeFormation) => void
  onModifier: () => void
  onRetenir: () => void
}) {
  const a = f.actions
  const restants = f.nombre - f.participants.length
  return (
    <tr className={f.etat === 'PROPOSEE' || ecartee(f) ? 'masque-impression' : undefined}>
      <td>
        <strong>{f.intitule}</strong>
        <div className="discret">
          {f.nature === 'PERFECTIONNEMENT' ? 'Perfectionnement' : 'Formation'} · {f.direction}
        </div>
        <div className="texte-multiligne">{f.objectif}</div>
      </td>
      <td>
        {f.dateDebut ? `Du ${dateFr(f.dateDebut)} au ${dateFr(f.dateFin)}` : `Prévue ${periode(f.trimestre)}`}
        <div className="discret">
          {[f.organisme, f.lieu, f.etranger && "à l'étranger"].filter(Boolean).join(' · ') || 'Organisme à choisir'}
        </div>
      </td>
      <td>
        {f.participants.length > 0 && (
          <ul className="liste-occupants">
            {f.participants.map((p) => (
              <li key={p.id}>
                {p.nom}
                {p.present === false && <span className="discret"> (absent)</span>}
                {p.present === null && p.recent && <span className="discret"> · moins de deux ans de service</span>}
              </li>
            ))}
          </ul>
        )}
        {f.etat !== 'REALISEE' && restants > 0 && (
          <span className="discret">
            {restants} agent{restants > 1 && 's'} à désigner
          </span>
        )}
      </td>
      <td className="nombre">{f.cout === null ? <span className="discret">À estimer</span> : montantGourdes(f.cout)}</td>
      <td>
        <span className={`pastille ${PASTILLES[f.etat]}`}>{LIBELLES_ETAT_FORMATION[f.etat]}</span>
        {f.motif && <div>Motif : {f.motif}</div>}
        <div className="discret">Proposée par {f.proposeePar}</div>
        <div className="actions-formation masque-impression">
          {a.retenir && <button onClick={onRetenir}>Retenir</button>}
          {a.realiser && <button onClick={() => onEtape('realiser')}>Noter la réalisation</button>}
          {a.organiser && (
            <button className="lien" onClick={() => onEtape('organiser')}>
              {f.dateDebut ? 'Changer les dates' : 'Fixer les dates'}
            </button>
          )}
          {a.modifier && (
            <button className="lien" onClick={onModifier}>
              Modifier
            </button>
          )}
          {a.ecarter && (
            <button className="lien" onClick={() => onEtape('ecarter')}>
              Écarter
            </button>
          )}
          {a.supprimer && (
            <button className="lien" onClick={() => onEtape('supprimer')}>
              Retirer
            </button>
          )}
          {a.annuler && (
            <button className="lien" onClick={() => onEtape('annuler')}>
              Annuler la formation
            </button>
          )}
        </div>
      </td>
    </tr>
  )
}

/** Besoins de formation notés par les supérieurs dans les évaluations (décret du 17 mai 2005, art. 73). */
function Besoins({
  exercice,
  lireLesEvaluations,
  onFermer,
  onProposer,
}: {
  exercice: number
  lireLesEvaluations: boolean
  onFermer: () => void
  onProposer: (b: BesoinReleve) => void
}) {
  const { donnees, erreur } = useDonnees<BesoinReleve[]>(`/api/rh/plans-formation/${exercice}/besoins`)
  return (
    <Dialogue titre="Besoins notés dans les évaluations" onFermer={onFermer}>
      <p className="aide pleine-largeur">
        {lireLesEvaluations
          ? 'Évaluations rendues de cet exercice et du précédent. Votre consultation est inscrite au journal.'
          : 'Évaluations que vous avez rendues, pour cet exercice et le précédent.'}
      </p>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {!donnees && !erreur && <p>Chargement…</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun besoin de formation noté.</strong>
        </div>
      )}
      <ul className="agents-designes">
        {donnees?.map((b) => (
          <li key={`${b.agentId}-${b.origine}`}>
            <span>
              <strong>{b.agent}</strong> <span className="discret">{b.origine}</span>
              <span className="texte-multiligne besoin-note">{b.besoin}</span>
            </span>
            <button type="button" className="secondaire" onClick={() => onProposer(b)}>
              Proposer
            </button>
          </li>
        ))}
      </ul>
    </Dialogue>
  )
}
