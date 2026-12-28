import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { EnteteFiche, Tuile } from '../composants/Fiche.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { ACCES_EVALUATION } from './acces.ts'
import { DialogueCampagne } from './PageCampagnes.tsx'
import { Note, PastilleStatut } from './StatutEvaluation.tsx'
import {
  LIBELLES_CAMPAGNE,
  LIBELLES_STATUT,
  noteFr,
  type Campagne,
  type LigneEvaluation,
  type StatutEvaluation,
} from './types.ts'

type Action = 'ouverture' | 'cloture' | 'reouverture' | 'relance' | 'suppression'

/** Textes de confirmation de chaque action sur la campagne. */
const TEXTES: Record<Action, { titre: string; question: string; bouton: string }> = {
  ouverture: {
    titre: 'Ouvrir la campagne',
    question: 'Les agents concernés et leurs supérieurs seront prévenus. Le questionnaire ne pourra plus changer.',
    bouton: 'Ouvrir',
  },
  cloture: {
    titre: 'Clore la campagne',
    question: "Les évaluations non terminées resteront en l'état. Vous pourrez rouvrir la campagne.",
    bouton: 'Clore',
  },
  reouverture: { titre: 'Rouvrir la campagne', question: 'Chacun pourra de nouveau remplir ses évaluations.', bouton: 'Rouvrir' },
  relance: {
    titre: 'Envoyer un rappel',
    question: 'Un rappel partira à chaque agent et à chaque supérieur qui a encore quelque chose à faire.',
    bouton: 'Envoyer le rappel',
  },
  suppression: { titre: 'Supprimer la campagne', question: 'Ce brouillon sera supprimé.', bouton: 'Supprimer' },
}

/** Suivi d'une campagne par la DRH : avancement et évaluation de chaque agent. */
export default function PageCampagne() {
  const { id } = useParams()
  const naviguer = useNavigate()
  const { aPermission } = useAuth()
  const gerer = ACCES_EVALUATION.gerer.some(aPermission)
  const { donnees: c, erreur, recharger } = useDonnees<Campagne>(`/api/evaluations/campagnes/${id}`)
  const { donnees: lignes, recharger: rechargerSuivi } = useDonnees<LigneEvaluation[]>(`/api/evaluations/campagnes/${id}/suivi`)
  const [filtre, setFiltre] = useState<StatutEvaluation | 'SANS_EVALUATEUR' | ''>('')
  const [recherche, setRecherche] = useState('')
  const [action, setAction] = useState<Action | null>(null)
  const [edition, setEdition] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!c) return <p className="chargement">Chargement…</p>

  // Exécute l'action confirmée, puis recharge la campagne et le suivi.
  const executer = async (a: Action) => {
    setAction(null)
    setMessage(null)
    setErreurAction(null)
    try {
      if (a === 'suppression') {
        await api.supprimer(`/api/evaluations/campagnes/${c.id}`)
        naviguer('/evaluations/campagnes')
        return
      }
      const r = await api.post<{ creees?: number; prevenus?: number } | undefined>(`/api/evaluations/campagnes/${c.id}/${a}`)
      if (r?.creees !== undefined) setMessage(`${r.creees} évaluation(s) créée(s).`)
      if (r?.prevenus !== undefined) setMessage(`${r.prevenus} personne(s) prévenue(s).`)
      recharger()
      rechargerSuivi()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  const toutes = lignes ?? []
  const nombre = (s: StatutEvaluation) => toutes.filter((l) => l.statut === s).length
  const sansEvaluateur = toutes.filter((l) => l.evaluateurId === null).length
  const notes = toutes.flatMap((l) => (l.note === null ? [] : [l.note]))
  const q = recherche.trim().toLowerCase()
  const visibles = toutes.filter(
    (l) =>
      (filtre === '' || (filtre === 'SANS_EVALUATEUR' ? l.evaluateurId === null : l.statut === filtre)) &&
      (q === '' || `${l.agent} ${l.matricule} ${l.evaluateur ?? ''}`.toLowerCase().includes(q)),
  )

  return (
    <section>
      <p className="fil-fiche">
        <Link to="/evaluations/campagnes">← Campagnes d'évaluation</Link>
      </p>
      <EnteteFiche
        icone="calendrier"
        teinte="bleu"
        surtitre={`Exercice ${c.libelleExercice}`}
        titre={c.libelle}
        sousTitre={`Réponses des agents avant le ${dateFr(c.dateLimiteAgent)}, fin le ${dateFr(c.dateFin)}`}
        pastilles={<span className="pastille">{LIBELLES_CAMPAGNE[c.statut]}</span>}
        actions={
          gerer && (
            <>
              {c.statut === 'BROUILLON' && <button onClick={() => setAction('ouverture')}>Ouvrir la campagne</button>}
              {c.statut === 'OUVERTE' && (
                <>
                  <button onClick={() => setAction('relance')}>Envoyer un rappel</button>
                  <button className="secondaire" onClick={() => executer('ouverture')}>
                    Ajouter les nouveaux agents
                  </button>
                </>
              )}
              {c.statut !== 'CLOSE' && (
                <button className="secondaire" onClick={() => setEdition(true)}>
                  Modifier
                </button>
              )}
              {c.statut === 'OUVERTE' && (
                <button className="secondaire" onClick={() => setAction('cloture')}>
                  Clore
                </button>
              )}
              {c.statut === 'CLOSE' && (
                <button className="secondaire" onClick={() => setAction('reouverture')}>
                  Rouvrir
                </button>
              )}
              {c.statut === 'BROUILLON' && ACCES_EVALUATION.supprimer.some(aPermission) && (
                <button className="secondaire bouton-danger" onClick={() => setAction('suppression')}>
                  Supprimer
                </button>
              )}
            </>
          )
        }
        tuiles={
          c.statut !== 'BROUILLON' && (
            <>
              <Tuile libelle="Clôturées" icone="valide" teinte="vert">
                {nombre('CLOTUREE')} sur {toutes.length}
              </Tuile>
              <Tuile libelle="Attendent l'agent" icone="personne" teinte="ambre">
                {nombre('A_REMPLIR') + nombre('A_SIGNER')}
              </Tuile>
              <Tuile libelle="Attendent le supérieur" icone="sablier" teinte="violet">
                {nombre('A_EVALUER')}
              </Tuile>
              <Tuile libelle="Moyenne des notes" icone="diplome" teinte="bleu">
                {notes.length === 0 ? '—' : `${noteFr(notes.reduce((a, b) => a + b, 0) / notes.length)} / 5`}
              </Tuile>
            </>
          )
        }
      />
      {message && <p className="alerte alerte-succes">{message}</p>}
      {erreurAction && (
        <p className="alerte alerte-erreur" role="alert">
          {erreurAction}
        </p>
      )}
      {c.statut !== 'CLOSE' && sansEvaluateur > 0 && (
        <p className="alerte alerte-attention">
          {sansEvaluateur} évaluation(s) sans évaluateur : aucun responsable n'est désigné dans l'organigramme. Ouvrez-les
          pour en désigner un.
        </p>
      )}
      {c.statut !== 'BROUILLON' && (
        <>
          <div className="filtres">
            <label>
              Agent ou évaluateur
              <input type="search" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
            </label>
            <label>
              État
              <select value={filtre} onChange={(e) => setFiltre(e.target.value as typeof filtre)}>
                <option value="">Tous</option>
                {(Object.keys(LIBELLES_STATUT) as StatutEvaluation[]).map((s) => (
                  <option key={s} value={s}>
                    {LIBELLES_STATUT[s]}
                  </option>
                ))}
                <option value="SANS_EVALUATEUR">Sans évaluateur</option>
              </select>
            </label>
          </div>
          <table className="tableau">
            <thead>
              <tr>
                <th>Agent</th>
                <th>Évaluateur</th>
                <th>État</th>
                <th>Note</th>
              </tr>
            </thead>
            <tbody>
              {visibles.map((l) => (
                <tr key={l.id}>
                  <td>
                    <Link to={`/evaluations/${l.id}`}>{l.agent}</Link> <span className="discret">{l.matricule}</span>
                  </td>
                  <td>{l.evaluateur ?? <span className="texte-erreur">À désigner</span>}</td>
                  <td>
                    <PastilleStatut statut={l.statut} />
                  </td>
                  <td>
                    <Note note={l.note} />
                  </td>
                </tr>
              ))}
              {visibles.length === 0 && (
                <tr>
                  <td colSpan={4} className="discret">
                    Aucune évaluation.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </>
      )}
      {edition && (
        <DialogueCampagne
          campagne={c}
          onFermer={() => setEdition(false)}
          onFait={() => {
            setEdition(false)
            recharger()
            rechargerSuivi()
          }}
        />
      )}
      {action && (
        <Dialogue titre={TEXTES[action].titre} agrandissable={false} onFermer={() => setAction(null)}>
          <p>{TEXTES[action].question}</p>
          <div className="actions">
            <button className="secondaire" onClick={() => setAction(null)}>
              Annuler
            </button>
            <button className={action === 'suppression' ? 'danger' : ''} onClick={() => executer(action)}>
              {TEXTES[action].bouton}
            </button>
          </div>
        </Dialogue>
      )}
    </section>
  )
}
