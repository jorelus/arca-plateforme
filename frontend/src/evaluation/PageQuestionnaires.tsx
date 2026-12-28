import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Section } from '../composants/Formulaire.tsx'
import ChampsQuestion from './ChampsQuestion.tsx'
import { ACCES_EVALUATION } from './acces.ts'
import {
  LIBELLES_REPONDANT,
  LIBELLES_TYPE,
  ORDRE_RUBRIQUES,
  QUESTION_VIDE,
  RUBRIQUES,
  type Questionnaire,
  type SaisieQuestion,
} from './types.ts'

/** Questionnaires de la DRH : chaque campagne en choisit un. */
export default function PageQuestionnaires() {
  const { aPermission } = useAuth()
  const gerer = ACCES_EVALUATION.gerer.some(aPermission)
  const peutSupprimer = ACCES_EVALUATION.supprimer.some(aPermission)
  const { donnees, erreur, recharger } = useDonnees<Questionnaire[]>('/api/evaluations/questionnaires')
  const [edition, setEdition] = useState<Questionnaire | 'nouveau' | 'copie' | null>(null)
  const [source, setSource] = useState<Questionnaire | null>(null)
  const [aSupprimer, setASupprimer] = useState<Questionnaire | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)

  const supprimer = async (q: Questionnaire) => {
    setErreurAction(null)
    try {
      await api.supprimer(`/api/evaluations/questionnaires/${q.id}`)
      recharger()
    } catch (e) {
      setErreurAction(messageErreur(e))
    } finally {
      setASupprimer(null)
    }
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Questionnaires d'évaluation</h1>
        {gerer && <button onClick={() => setEdition('nouveau')}>Nouveau questionnaire</button>}
      </div>
      <p className="aide">
        Une modification vaut pour les évaluations créées ensuite : celles déjà ouvertes gardent leurs questions. Chaque
        supérieur peut aussi ajouter ses propres questions à ses subordonnés.
      </p>
      {(erreur || erreurAction) && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur ?? erreurAction}
        </p>
      )}
      {donnees?.map((q) => (
        <article key={q.id} className={`fiche-licence ${q.actif ? '' : 'retiree'}`}>
          <h2>
            {q.intitule} {!q.actif && <span className="pastille">Inactif</span>}
          </h2>
          {q.description && <p>{q.description}</p>}
          <details>
            <summary>
              {q.questions.length} question{q.questions.length > 1 ? 's' : ''}
            </summary>
            {ORDRE_RUBRIQUES.filter((r) => q.questions.some((x) => x.rubrique === r)).map((r) => (
              <div key={r}>
                <h3>{RUBRIQUES[r].libelle}</h3>
                <ul>
                  {q.questions
                    .filter((x) => x.rubrique === r)
                    .map((x) => (
                      <li key={x.id}>
                        {x.libelle}{' '}
                        <span className="discret">
                          {LIBELLES_TYPE[x.type]}, {LIBELLES_REPONDANT[x.repondant].toLowerCase()}
                          {!x.obligatoire && ', facultative'}
                        </span>
                      </li>
                    ))}
                </ul>
              </div>
            ))}
          </details>
          {gerer && (
            <div className="barre-actions">
              <button className="secondaire" onClick={() => setEdition(q)}>
                Modifier
              </button>
              <button
                className="secondaire"
                onClick={() => {
                  setSource(q)
                  setEdition('copie')
                }}
              >
                Dupliquer
              </button>
              {peutSupprimer && (
                <button className="secondaire bouton-danger" onClick={() => setASupprimer(q)}>
                  Supprimer
                </button>
              )}
            </div>
          )}
        </article>
      ))}
      {edition && (
        <FormulaireQuestionnaire
          questionnaire={typeof edition === 'object' ? edition : null}
          source={edition === 'copie' ? source : null}
          onFermer={() => setEdition(null)}
          onFait={() => {
            setEdition(null)
            recharger()
          }}
        />
      )}
      {aSupprimer && (
        <Dialogue titre="Supprimer le questionnaire" agrandissable={false} onFermer={() => setASupprimer(null)}>
          <p>Supprimer « {aSupprimer.intitule} » et ses questions ?</p>
          <div className="actions">
            <button className="secondaire" onClick={() => setASupprimer(null)}>
              Annuler
            </button>
            <button className="danger" onClick={() => supprimer(aSupprimer)}>
              Supprimer
            </button>
          </div>
        </Dialogue>
      )}
    </section>
  )
}

/** Une question du formulaire, avec une clé stable pour la déplacer sans perdre la saisie. */
type LigneSaisie = SaisieQuestion & { cle: number }
let prochaineCle = 1
/** Ligne du formulaire, avec une clé stable pour que React suive les questions déplacées. */
const ligne = (q: SaisieQuestion): LigneSaisie => ({
  rubrique: q.rubrique,
  libelle: q.libelle,
  type: q.type,
  repondant: q.repondant,
  obligatoire: q.obligatoire,
  cle: prochaineCle++,
})

/** Création, modification ou copie d'un questionnaire et de ses questions. */
function FormulaireQuestionnaire({
  questionnaire,
  source,
  onFermer,
  onFait,
}: {
  questionnaire: Questionnaire | null
  source: Questionnaire | null
  onFermer: () => void
  onFait: () => void
}) {
  const depart = questionnaire ?? source
  const [intitule, setIntitule] = useState(questionnaire?.intitule ?? (source ? `${source.intitule} (copie)` : ''))
  const [description, setDescription] = useState(depart?.description ?? '')
  const [actif, setActif] = useState(questionnaire?.actif ?? true)
  const [questions, setQuestions] = useState<LigneSaisie[]>(
    () => depart?.questions.map(ligne) ?? [ligne({ ...QUESTION_VIDE, rubrique: 'EFFICACITE', type: 'NOTE', repondant: 'LES_DEUX' })],
  )
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)

  // Échange une question avec sa voisine.
  const deplacer = (i: number, pas: number) =>
    setQuestions((l) => {
      const n = [...l]
      ;[n[i], n[i + pas]] = [n[i + pas], n[i]]
      return n
    })

  return (
    <Dialogue titre={questionnaire ? 'Modifier le questionnaire' : 'Nouveau questionnaire'} grande onFermer={onFermer}>
      <form
        onSubmit={async (e) => {
          e.preventDefault()
          setErreur(null)
          setEnvoi(true)
          try {
            const corps = {
              intitule: intitule.trim(),
              description: description.trim() || null,
              actif,
              questions: questions.map(({ rubrique, libelle, type, repondant, obligatoire }) => ({
                rubrique,
                libelle,
                type,
                repondant,
                obligatoire,
              })),
              version: questionnaire?.version ?? null,
            }
            if (questionnaire) await api.put(`/api/evaluations/questionnaires/${questionnaire.id}`, corps)
            else await api.post('/api/evaluations/questionnaires', corps)
            onFait()
          } catch (ex) {
            setErreur(messageErreur(ex))
          } finally {
            setEnvoi(false)
          }
        }}
      >
        <NoteRequis />
        <Section titre="Présentation" icone="document" teinte="bleu">
          <label>
            <span>
              Intitulé
              <Requis />
            </span>
            <input value={intitule} maxLength={150} required onChange={(e) => setIntitule(e.target.value)} />
          </label>
          <label>
            Description
            <input value={description} maxLength={500} onChange={(e) => setDescription(e.target.value)} />
          </label>
          <label className="case">
            <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
            Proposé pour les nouvelles campagnes
          </label>
        </Section>
        {questions.map((q, i) => (
          <Section
            key={q.cle}
            titre={`Question ${i + 1}`}
            icone={RUBRIQUES[q.rubrique].icone}
            teinte={RUBRIQUES[q.rubrique].teinte}
            colonnes={false}
          >
            <ChampsQuestion
              question={q}
              onChange={(n) => setQuestions((l) => l.map((x) => (x.cle === q.cle ? { ...n, cle: q.cle } : x)))}
            />
            <div className="barre-question">
              <button type="button" className="lien" disabled={i === 0} aria-label={`Monter la question ${i + 1}`} onClick={() => deplacer(i, -1)}>
                Monter
              </button>
              <button
                type="button"
                className="lien"
                disabled={i === questions.length - 1}
                aria-label={`Descendre la question ${i + 1}`}
                onClick={() => deplacer(i, 1)}
              >
                Descendre
              </button>
              <button
                type="button"
                className="lien"
                disabled={questions.length === 1}
                aria-label={`Retirer la question ${i + 1}`}
                onClick={() => setQuestions((l) => l.filter((x) => x.cle !== q.cle))}
              >
                Retirer
              </button>
            </div>
          </Section>
        ))}
        <div className="pleine-largeur">
          <button type="button" className="secondaire" onClick={() => setQuestions((l) => [...l, ligne(QUESTION_VIDE)])}>
            Ajouter une question
          </button>
        </div>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" disabled={envoi}>
            Enregistrer
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
