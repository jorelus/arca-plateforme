import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, ErreurApi } from '../api/client.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import { CarteFiche, EnteteFiche, Tuile } from '../composants/Fiche.tsx'
import Icone from '../composants/Icone.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChampSignature from '../rh/ChampSignature.tsx'
import ChampsQuestion from './ChampsQuestion.tsx'
import {
  ECHELLE,
  LIBELLES_STATUT,
  ORDRE_RUBRIQUES,
  QUESTION_VIDE,
  RUBRIQUES,
  mention,
  noteFr,
  type Evaluation,
  type QuestionPosee,
  type SaisieQuestion,
} from './types.ts'

type Reponse = { valeur: number | null; texte: string }
type Dialogues = 'envoyer' | 'rendre' | 'question' | 'signer' | 'constat' | 'renvoi' | 'designer'

/** Texte nettoyé ; un texte vide devient null. */
const vide = (v: string) => (v.trim() === '' ? null : v.trim())

/** Une évaluation : réponses de l'agent, évaluation du supérieur, signatures. */
export default function PageEvaluation() {
  const { id } = useParams()
  return <Contenu key={id} id={id!} />
}

/** Contenu de la page : questions, réponses, conclusion et signatures, selon ce que l'agent connecté peut faire. */
function Contenu({ id }: { id: string }) {
  const { donnees, erreur } = useDonnees<Evaluation>(`/api/evaluations/${id}`)
  // Chaque action renvoie l'évaluation à jour : pas de second chargement.
  const [aJour, setAJour] = useState<Evaluation | null>(null)
  // Saisie en cours, question par question : elle survit à l'ajout d'une question.
  const [saisies, setSaisies] = useState<Record<number, Reponse>>({})
  const [bilan, setBilan] = useState<{ entretienLe?: string; appreciation?: string; objectifs?: string; besoinsFormation?: string }>({})
  const [dialogue, setDialogue] = useState<Dialogues | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  const [manquantes, setManquantes] = useState<number[]>([])
  const [signature, setSignature] = useState('')
  const [texte, setTexte] = useState('')
  const [observations, setObservations] = useState('')
  const [question, setQuestion] = useState<SaisieQuestion>(QUESTION_VIDE)
  const [pourTous, setPourTous] = useState(false)
  const e = aJour ?? donnees
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!e) return <p className="chargement">Chargement…</p>

  const r = e.resume
  const a = e.actions
  const url = `/api/evaluations/${id}`
  const saisit = a.repondre || a.evaluer
  // Vrai si l'agent connecté doit répondre à cette question.
  const concernee = (q: QuestionPosee) => (a.repondre ? q.repondant !== 'SUPERIEUR' : a.evaluer && q.repondant !== 'AGENT')
  // Réponse à afficher : la saisie en cours, sinon celle déjà enregistrée.
  const reponse = (q: QuestionPosee): Reponse =>
    saisies[q.id] ??
    (a.repondre
      ? { valeur: q.agentValeur, texte: q.agentTexte ?? '' }
      : { valeur: q.superieurValeur, texte: q.superieurTexte ?? '' })
  // Valeur d'un champ de la conclusion : la saisie en cours, sinon celle déjà enregistrée.
  const champ = (c: 'entretienLe' | 'appreciation' | 'objectifs' | 'besoinsFormation') => bilan[c] ?? e[c] ?? ''

  // Après une action réussie : évaluation à jour, message, et champs du dialogue vidés.
  const reussi = (n: Evaluation, texteMessage: string) => {
    setAJour(n)
    setMessage(texteMessage)
    setDialogue(null)
    setSignature('')
    setTexte('')
    setObservations('')
    setManquantes([])
    setErreurAction(null)
    window.scrollTo?.({ top: 0 })
  }
  /** Marque les questions sans réponse, puis laisse le dialogue afficher le message. */
  const relever = async (appel: () => Promise<void>) => {
    try {
      await appel()
    } catch (ex) {
      if (ex instanceof ErreurApi && Array.isArray(ex.details.questions)) setManquantes(ex.details.questions as number[])
      throw ex
    }
  }
  // Enregistre un brouillon ou, si c'est définitif, envoie les réponses ou rend l'évaluation signée.
  const envoyer = async (definitif: boolean) => {
    const reponses = e.questions.filter(concernee).map((q) => {
      const x = reponse(q)
      return { questionId: q.id, valeur: x.valeur, texte: vide(x.texte) }
    })
    const n = a.repondre
      ? await api.put<Evaluation>(`${url}/reponses`, { reponses, envoyer: definitif })
      : await api.put<Evaluation>(`${url}/evaluation`, {
          reponses,
          entretienLe: vide(champ('entretienLe')),
          appreciation: vide(champ('appreciation')),
          objectifs: vide(champ('objectifs')),
          besoinsFormation: vide(champ('besoinsFormation')),
          rendre: definitif,
          signature: definitif ? signature : null,
        })
    setSaisies({})
    setBilan({})
    reussi(n, !definitif ? 'Brouillon enregistré.' : a.repondre ? 'Vos réponses sont envoyées à votre supérieur.' : "Évaluation rendue : l'agent est prévenu.")
  }
  const enregistrer = async () => {
    setMessage(null)
    setErreurAction(null)
    try {
      await envoyer(false)
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }
  const retirer = async (q: QuestionPosee) => {
    setErreurAction(null)
    try {
      setAJour(await api.supprimer<Evaluation>(`${url}/questions/${q.id}`))
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }

  const sansReponse = (q: QuestionPosee) => {
    const x = reponse(q)
    return concernee(q) && q.obligatoire && (q.type === 'TEXTE' ? !vide(x.texte) : x.valeur === null)
  }
  const restantes = e.questions.filter(sansReponse).length
  const rendue = e.evalueLe !== null

  return (
    <section>
      <p className="fil-fiche">
        <Link to="/evaluations">← Mes évaluations</Link>
      </p>
      <EnteteFiche
        icone="diplome"
        teinte="violet"
        surtitre={`Évaluation ${r.exercice}`}
        titre={r.agent}
        sousTitre={[r.poste, e.direction, `matricule ${r.matricule}`].filter(Boolean).join(', ')}
        pastilles={<span className="pastille">{r.campagneOuverte ? LIBELLES_STATUT[r.statut] : `${LIBELLES_STATUT[r.statut]}, campagne close`}</span>}
        actions={
          <>
            {a.signer && <button onClick={() => setDialogue('signer')}>Prendre connaissance et signer</button>}
            {a.connaissancePapier && <button onClick={() => setDialogue('constat')}>Constater la prise de connaissance</button>}
            {a.designer && (
              <button className="secondaire" onClick={() => setDialogue('designer')}>
                {r.evaluateurId === null ? "Désigner l'évaluateur" : "Changer d'évaluateur"}
              </button>
            )}
            {a.renvoyer && (
              <button className="secondaire" onClick={() => setDialogue('renvoi')}>
                Renvoyer au supérieur
              </button>
            )}
            {a.ajouterQuestion && (
              <button
                className="secondaire"
                onClick={() => {
                  setQuestion({ ...QUESTION_VIDE, repondant: r.statut === 'A_REMPLIR' ? 'AGENT' : 'SUPERIEUR' })
                  setPourTous(false)
                  setDialogue('question')
                }}
              >
                Ajouter ma question
              </button>
            )}
            <Link className="bouton bouton-secondaire" to={`/evaluations/${id}/fiche`}>
              Fiche à imprimer
            </Link>
          </>
        }
        tuiles={
          <>
            <Tuile libelle="Évaluateur" icone="personne" teinte="bleu">
              {r.evaluateur ?? 'À désigner'}
            </Tuile>
            <Tuile libelle="Réponses de l'agent" icone="commentaire" teinte="ambre">
              {e.agentSoumisLe ? `Envoyées le ${dateFr(e.agentSoumisLe)}` : r.statut === 'A_REMPLIR' ? `Avant le ${dateFr(r.dateLimiteAgent)}` : 'Non reçues'}
            </Tuile>
            <Tuile libelle="Note moyenne" icone="diplome" teinte="violet">
              {r.note === null ? '—' : `${noteFr(r.note)} / 5, ${mention(r.note).toLowerCase()}`}
            </Tuile>
          </>
        }
      />
      {message && (
        <p className="alerte alerte-succes" role="status">
          {message}
        </p>
      )}
      {erreurAction && (
        <p className="alerte alerte-erreur" role="alert">
          {erreurAction}
        </p>
      )}
      {a.repondre && (
        <p className="alerte alerte-info">
          Évaluez votre propre travail et préparez l'entretien. Votre supérieur ne voit vos réponses qu'une fois envoyées.
        </p>
      )}
      {a.evaluer && (
        <p className="alerte alerte-info">
          Menez l'entretien avec l'agent, puis notez chaque point de 1 (insuffisant) à 5 (excellent). L'agent et la DRH ne
          voient votre évaluation qu'une fois rendue.
        </p>
      )}
      {e.objectifsPrecedents && (
        <CarteFiche titre={`Objectifs fixés en ${e.exercicePrecedent}`} icone="frise" teinte="vert" libre className="carte-circuit">
          <p className="texte-multiligne">{e.objectifsPrecedents}</p>
        </CarteFiche>
      )}

      {ORDRE_RUBRIQUES.filter((x) => e.questions.some((q) => q.rubrique === x)).map((rub) => (
        <CarteFiche key={rub} titre={RUBRIQUES[rub].libelle} icone={RUBRIQUES[rub].icone} teinte={RUBRIQUES[rub].teinte} libre className="carte-circuit">
          {e.questions
            .filter((q) => q.rubrique === rub)
            .map((q) => (
              <div key={q.id} className={`eval-question ${manquantes.includes(q.id) && sansReponse(q) ? 'eval-manquante' : ''}`}>
                <div className="eval-libelle">
                  {q.libelle}
                  {concernee(q) && q.obligatoire && <span className="marque-requis" aria-hidden="true" />}
                  {q.propre && <span className="pastille">Question du supérieur</span>}
                  {q.propre && a.ajouterQuestion && (r.statut === 'A_REMPLIR' || q.repondant === 'SUPERIEUR') && (
                    <button className="lien" aria-label={`Retirer la question ${q.libelle}`} onClick={() => retirer(q)}>
                      Retirer
                    </button>
                  )}
                </div>
                {q.repondant !== 'SUPERIEUR' && !a.repondre && (
                  <Lecture qui="Agent" q={q} valeur={q.agentValeur} texte={q.agentTexte} attente={e.agentSoumisLe === null} />
                )}
                {concernee(q) ? (
                  <Saisie q={q} reponse={reponse(q)} commentaire={a.evaluer} onChange={(x) => setSaisies((s) => ({ ...s, [q.id]: x }))} />
                ) : (
                  q.repondant !== 'AGENT' &&
                  rendue && <Lecture qui="Supérieur" q={q} valeur={q.superieurValeur} texte={q.superieurTexte} attente={false} />
                )}
              </div>
            ))}
        </CarteFiche>
      ))}

      {a.evaluer ? (
        <CarteFiche titre="Conclusion de l'entretien" icone="document" teinte="brique" libre className="carte-circuit">
          <label className="champ-date">
            <span>
              Date de l'entretien
              <span className="marque-requis" aria-hidden="true" />
            </span>
            <input type="date" max={aujourdhuiIso()} value={champ('entretienLe')} onChange={(x) => setBilan((b) => ({ ...b, entretienLe: x.target.value }))} />
          </label>
          <label>
            <span>
              Appréciation générale
              <span className="marque-requis" aria-hidden="true" />
            </span>
            <textarea rows={4} maxLength={4000} value={champ('appreciation')} onChange={(x) => setBilan((b) => ({ ...b, appreciation: x.target.value }))} />
          </label>
          <label>
            Objectifs pour la prochaine période
            <textarea rows={3} maxLength={4000} value={champ('objectifs')} onChange={(x) => setBilan((b) => ({ ...b, objectifs: x.target.value }))} />
          </label>
          <label>
            Besoins de formation
            <textarea rows={2} maxLength={4000} value={champ('besoinsFormation')} onChange={(x) => setBilan((b) => ({ ...b, besoinsFormation: x.target.value }))} />
          </label>
        </CarteFiche>
      ) : (
        rendue && <Conclusion e={e} />
      )}

      {saisit && (
        <div className="eval-barre">
          <span className="discret">
            {restantes === 0 ? 'Toutes les réponses obligatoires sont données.' : `${restantes} réponse(s) obligatoire(s) à donner.`}
          </span>
          <button className="secondaire" onClick={enregistrer}>
            Enregistrer le brouillon
          </button>
          <button onClick={() => setDialogue(a.repondre ? 'envoyer' : 'rendre')}>
            {a.repondre ? 'Envoyer à mon supérieur' : "Rendre l'évaluation"}
          </button>
        </div>
      )}

      {dialogue === 'envoyer' && (
        <FormulaireDialogue
          titre="Envoyer mes réponses"
          libelleEnvoi="Envoyer"
          icone="courriel"
          teinte="bleu"
          intro="Une fois envoyées, vos réponses ne se modifient plus."
          onFermer={() => setDialogue(null)}
          envoyer={() => relever(() => envoyer(true))}
        >
          {null}
        </FormulaireDialogue>
      )}
      {dialogue === 'rendre' && (
        <FormulaireDialogue
          titre="Rendre l'évaluation"
          libelleEnvoi="Signer et rendre"
          icone="valide"
          teinte="violet"
          intro="L'agent la recevra pour en prendre connaissance. Vous ne pourrez plus la modifier."
          onFermer={() => setDialogue(null)}
          envoyer={() => relever(() => envoyer(true))}
        >
          <ChampSignature valeur={signature} onChange={setSignature} document="la fiche d'évaluation" />
        </FormulaireDialogue>
      )}
      {dialogue === 'question' && (
        <FormulaireDialogue
          titre="Ajouter ma question"
          libelleEnvoi="Ajouter"
          icone="commentaire"
          teinte="sarcelle"
          intro={
            r.statut === 'A_REMPLIR'
              ? "Elle s'ajoute au questionnaire de la DRH pour cette évaluation."
              : "L'agent a déjà répondu : vous pouvez encore ajouter une question à laquelle vous répondez vous-même."
          }
          onFermer={() => setDialogue(null)}
          envoyer={async () => reussi(await api.post<Evaluation>(`${url}/questions`, { question, pourTous }), 'Question ajoutée.')}
        >
          <ChampsQuestion question={question} onChange={setQuestion} repondants={r.statut === 'A_REMPLIR' ? undefined : ['SUPERIEUR']} />
          <label className="case">
            <input type="checkbox" checked={pourTous} onChange={(x) => setPourTous(x.target.checked)} />
            La poser à tous mes subordonnés de cette campagne qui n'ont pas encore répondu
          </label>
        </FormulaireDialogue>
      )}
      {dialogue === 'signer' && (
        <FormulaireDialogue
          titre="Prendre connaissance et signer"
          libelleEnvoi="Signer"
          icone="valide"
          teinte="vert"
          intro="Signer veut dire que vous avez lu votre évaluation, pas que vous êtes d'accord avec elle."
          onFermer={() => setDialogue(null)}
          envoyer={async () => reussi(await api.post<Evaluation>(`${url}/signature`, { observations: vide(observations), signature }), 'Évaluation signée.')}
        >
          <label>
            Vos observations (facultatif)
            <textarea rows={4} maxLength={4000} value={observations} onChange={(x) => setObservations(x.target.value)} />
          </label>
          <ChampSignature valeur={signature} onChange={setSignature} document="la fiche d'évaluation" />
        </FormulaireDialogue>
      )}
      {dialogue === 'constat' && (
        <FormulaireDialogue
          titre="Constater la prise de connaissance"
          icone="document"
          teinte="ambre"
          intro="Pour un agent sans compte, ou qui n'a pas signé avant la fin de la campagne."
          onFermer={() => setDialogue(null)}
          envoyer={async () =>
            reussi(await api.post<Evaluation>(`${url}/constat`, { mention: texte, observations: vide(observations) }), 'Évaluation clôturée.')
          }
        >
          <label>
            Comment l'agent en a pris connaissance, ou pourquoi il n'a pas signé
            <textarea rows={2} maxLength={500} required value={texte} onChange={(x) => setTexte(x.target.value)} />
          </label>
          <label>
            Observations de l'agent
            <textarea rows={3} maxLength={4000} value={observations} onChange={(x) => setObservations(x.target.value)} />
          </label>
        </FormulaireDialogue>
      )}
      {dialogue === 'renvoi' && (
        <FormulaireDialogue
          titre="Renvoyer au supérieur"
          libelleEnvoi="Renvoyer"
          icone="alerte"
          teinte="brique"
          intro="Le supérieur pourra corriger son évaluation, puis la signera de nouveau."
          onFermer={() => setDialogue(null)}
          envoyer={async () => reussi(await api.post<Evaluation>(`${url}/renvoi`, { motif: texte }), 'Évaluation renvoyée au supérieur.')}
        >
          <label>
            Motif
            <textarea rows={3} maxLength={400} required value={texte} onChange={(x) => setTexte(x.target.value)} />
          </label>
        </FormulaireDialogue>
      )}
      {dialogue === 'designer' && <DialogueEvaluateur e={e} onFermer={() => setDialogue(null)} onFait={(n) => reussi(n, 'Évaluateur désigné.')} />}
    </section>
  )
}

/** Champ de réponse adapté au type de question : texte libre, note de 1 à 5, ou oui/non. */
function Saisie({
  q,
  reponse,
  commentaire,
  onChange,
}: {
  q: QuestionPosee
  reponse: Reponse
  commentaire: boolean
  onChange: (r: Reponse) => void
}) {
  if (q.type === 'TEXTE') {
    return (
      <textarea
        className="eval-texte"
        rows={3}
        maxLength={4000}
        aria-label={q.libelle}
        value={reponse.texte}
        onChange={(e) => onChange({ ...reponse, texte: e.target.value })}
      />
    )
  }
  const choix = q.type === 'NOTE' ? ECHELLE.map((l, i) => ({ valeur: i + 1, court: String(i + 1), libelle: l })) : [
    { valeur: 1, court: 'Oui', libelle: 'Oui' },
    { valeur: 0, court: 'Non', libelle: 'Non' },
  ]
  return (
    <div className="eval-saisie">
      <div className="eval-echelle" role="radiogroup" aria-label={q.libelle}>
        {choix.map((c) => (
          <label key={c.valeur} title={c.libelle} className={reponse.valeur === c.valeur ? 'eval-choisi' : ''}>
            <input
              type="radio"
              name={`q${q.id}`}
              aria-label={c.court === c.libelle ? c.libelle : `${c.court}, ${c.libelle}`}
              checked={reponse.valeur === c.valeur}
              onChange={() => onChange({ ...reponse, valeur: c.valeur })}
            />
            {c.court}
          </label>
        ))}
        {q.type === 'NOTE' && reponse.valeur !== null && <span className="discret">{ECHELLE[reponse.valeur - 1]}</span>}
      </div>
      {commentaire && (
        <input
          placeholder="Commentaire (facultatif)"
          aria-label={`Commentaire : ${q.libelle}`}
          maxLength={4000}
          value={reponse.texte}
          onChange={(e) => onChange({ ...reponse, texte: e.target.value })}
        />
      )}
    </div>
  )
}

/** Réponse en lecture seule, de l'agent ou du supérieur. */
function Lecture({ qui, q, valeur, texte, attente }: { qui: string; q: QuestionPosee; valeur: number | null; texte: string | null; attente: boolean }) {
  const reponse = valeur === null ? null : q.type === 'NOTE' ? `${valeur} / 5, ${ECHELLE[valeur - 1].toLowerCase()}` : valeur === 1 ? 'Oui' : 'Non'
  return (
    <div className="eval-lecture">
      <span className="eval-qui">{qui}</span>
      <span className="texte-multiligne">
        {reponse && <strong>{reponse}</strong>}
        {reponse && texte && ' : '}
        {texte}
        {!reponse && !texte && <span className="non-renseigne">{attente ? 'Pas encore reçu' : 'Sans réponse'}</span>}
      </span>
    </div>
  )
}

/** Conclusion du supérieur et signatures, avec leur code de vérification. */
function Conclusion({ e }: { e: Evaluation }) {
  return (
    <CarteFiche titre="Conclusion et signatures" icone="document" teinte="brique" className="carte-circuit">
      <dt>Entretien</dt>
      <dd>{dateFr(e.entretienLe)}</dd>
      <dt>Appréciation générale</dt>
      <dd className="texte-multiligne">{e.appreciation}</dd>
      <dt>Objectifs</dt>
      <dd className="texte-multiligne">{e.objectifs ?? '—'}</dd>
      <dt>Besoins de formation</dt>
      <dd className="texte-multiligne">{e.besoinsFormation ?? '—'}</dd>
      <dt>Supérieur</dt>
      <dd>
        Signé par {e.signataire}, le {dateHeureFr(e.evalueLe)} <span className="code-verification">{e.codeSignature}</span>
      </dd>
      {e.connaissanceLe && (
        <>
          <dt>Agent</dt>
          <dd>
            {e.mentionDrh ? `Constaté par la DRH le ${dateHeureFr(e.connaissanceLe)} : ${e.mentionDrh}` : (
              <>
                Signé par {e.signataireAgent}, le {dateHeureFr(e.connaissanceLe)} <span className="code-verification">{e.codeAgent}</span>
              </>
            )}
          </dd>
          <dt>Observations de l'agent</dt>
          <dd className="texte-multiligne">{e.observationsAgent ?? '—'}</dd>
        </>
      )}
    </CarteFiche>
  )
}

/** Désignation de l'évaluateur par la DRH. */
function DialogueEvaluateur({ e, onFermer, onFait }: { e: Evaluation; onFermer: () => void; onFait: (n: Evaluation) => void }) {
  const { donnees, erreur } = useDonnees<{ id: number; nom: string; fonction: string | null }[]>('/api/evaluations/evaluateurs')
  const [choix, setChoix] = useState<number | null>(null)
  return (
    <FormulaireDialogue
      titre="Désigner l'évaluateur"
      libelleEnvoi="Désigner"
      icone="personne"
      teinte="bleu"
      intro={`En principe, le supérieur immédiat de ${e.resume.agent}. À changer en cas de poste vacant, d'intérim ou de mutation.`}
      onFermer={onFermer}
      envoyer={async () => onFait(await api.put<Evaluation>(`/api/evaluations/${e.resume.id}/evaluateur`, { utilisateurId: choix }))}
    >
      <ChoixListe
        libelle="Évaluateur"
        options={donnees?.map((u) => ({ id: u.id, libelle: u.nom, detail: u.fonction })) ?? null}
        valeur={choix}
        onChange={setChoix}
        requis
        erreur={erreur}
        consigne="Choisissez une personne dans la liste."
        vide="Aucune personne trouvée."
      />
      <p className="aide">
        <Icone nom="alerte" taille={14} /> Seule la personne désignée pourra remplir l'évaluation.
      </p>
    </FormulaireDialogue>
  )
}
