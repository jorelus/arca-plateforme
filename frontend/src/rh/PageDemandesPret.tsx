import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { DialogueDecisionPapier } from './DecisionPapier.tsx'
import type { SignatairePapier } from './decisionPapier.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import { montantGourdes } from './formats.ts'

interface DemandePretVue {
  id: number
  agent: string
  matricule: string
  poste: string | null
  etat: 'DEMANDE' | 'VISE'
  montant: number
  mensualite: number
  demandeLe: string
  viseLe: string | null
  /** À l'étape de la DRH seulement : la direction générale ne voit pas le salaire. */
  retenue: { salaire: number | null; retenue: number; net: number | null } | null
  /** Le DG s'est réservé la demande. */
  reserveePar: string | null
  actions: { decider: boolean; reserver: boolean; leverReserve: boolean; papier?: SignatairePapier | null }
  decideLe: string | null
  decidePar: string | null
}

/** Durée du remboursement, en mois, arrondie au mois supérieur. */
const duree = (d: DemandePretVue) => `${Math.ceil(d.montant / d.mensualite)} mois`

/** Prêts internes demandés par les agents : la DRH répond d'abord, puis le DG. */
export default function PageDemandesPret() {
  const decideDg = useAuth().aPermission('RH_PRET_DECIDER')
  const { donnees, erreur, recharger } = useDonnees<DemandePretVue[]>('/api/rh/demandes-pret')
  const [reponse, setReponse] = useState<{ demande: DemandePretVue; accorder: boolean } | null>(null)
  const [papier, setPapier] = useState<DemandePretVue | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)
  // Changé après chaque décision : la liste des décisions du DGA se recharge avec la file.
  const [version, setVersion] = useState(0)

  // Le DG se réserve la demande, ou la rend.
  const reserver = async (d: DemandePretVue, oui: boolean) => {
    setEchec(null)
    try {
      await api.post(`/api/rh/demandes-pret/${d.id}/reserve`, { reserver: oui })
      setMessage(oui ? 'Demande réservée.' : 'Demande rendue.')
      recharger()
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Prêts internes à décider</h1>
          <p className="discret sous-titre">
            Prêts de l'ARCA, sans intérêt, remboursés par une retenue sur le salaire. La DRH répond, puis la Direction générale.
          </p>
        </div>
        {donnees && donnees.length > 0 && <span className="pastille pastille-attente">{donnees.length} en attente</span>}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {(erreur || echec) && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur ?? echec}
        </p>
      )}
      {donnees && donnees.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun prêt à décider.</strong>
          <span className="discret">
            {decideDg
              ? "Une demande arrive ici après l'accord de la DRH, et vous serez notifié."
              : 'Une demande arrive ici dès que l\'agent l\'envoie, et vous serez notifié.'}
          </span>
        </div>
      )}
      {donnees?.map((d) => (
        <article key={d.id} className="carte-demande" aria-label={`Prêt demandé par ${d.agent}`}>
          <header className="carte-demande-entete">
            <div>
              <h2>
                {d.agent} <code className="code-entite">{d.matricule}</code>
              </h2>
              <span className="discret">
                {d.poste && `${d.poste} · `}Demandé le {dateHeureFr(d.demandeLe)}
                {d.viseLe && ` · Accord de la DRH le ${dateHeureFr(d.viseLe)}`}
              </span>
            </div>
            {d.reserveePar && <span className="pastille pastille-attente">Réservée au DG : {d.reserveePar}</span>}
          </header>
          <p>
            <strong>{montantGourdes(d.montant)}</strong>, remboursés à raison de{' '}
            <strong>{montantGourdes(d.mensualite)}</strong> par mois pendant {duree(d)}.
          </p>
          {d.retenue && (
            <p className="discret">
              {d.retenue.net === null
                ? "Le salaire n'est pas renseigné au dossier."
                : `Salaire mensuel après cette retenue : ${montantGourdes(d.retenue.net - d.mensualite)}, au lieu de ${montantGourdes(d.retenue.net)} aujourd'hui, hors primes.`}
            </p>
          )}
          <div className="actions">
            {d.actions.reserver && (
              <button className="lien" onClick={() => reserver(d, true)}>
                Me réserver la demande
              </button>
            )}
            {d.actions.leverReserve && (
              <button className="lien" onClick={() => reserver(d, false)}>
                Ne plus me la réserver
              </button>
            )}
            {d.actions.decider ? (
              <>
                <button
                  className="secondaire bouton-danger"
                  onClick={() => setReponse({ demande: d, accorder: false })}
                >
                  Refuser
                </button>
                <button onClick={() => setReponse({ demande: d, accorder: true })}>Accorder</button>
              </>
            ) : d.actions.papier ? (
              <button onClick={() => setPapier(d)}>Enregistrer la décision signée sur papier</button>
            ) : (
              <span className="discret">Le DG décidera de cette demande.</span>
            )}
          </div>
        </article>
      ))}
      {decideDg && <DecisionsDuDga key={version} onFait={setMessage} />}
      {papier?.actions.papier && (
        <DialogueDecisionPapier
          signataire={papier.actions.papier}
          url={`/api/rh/demandes-pret/${papier.id}`}
          objet={`Prêt de ${montantGourdes(papier.montant)} demandé par ${papier.agent}`}
          libelles={{ accorder: 'Prêt accordé', refuser: 'Prêt refusé' }}
          onFermer={() => setPapier(null)}
          onFait={() => {
            setMessage(`Décision enregistrée pour ${papier.agent}.`)
            setPapier(null)
            recharger()
          }}
        />
      )}
      {reponse && (
        <Reponse
          {...reponse}
          onFermer={() => setReponse(null)}
          onFait={() => {
            const { demande, accorder } = reponse
            setMessage(
              !accorder
                ? `Prêt refusé pour ${demande.agent}.`
                : demande.etat === 'DEMANDE'
                  ? `Accord donné pour ${demande.agent} : la demande passe à la Direction générale.`
                  : `Prêt accordé à ${demande.agent}.`,
            )
            setReponse(null)
            setVersion((v) => v + 1)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Décisions prises par le DGA avant le 29 décembre 2026, que le DG peut encore revoir ; rien pour les autres. */
function DecisionsDuDga({ onFait }: { onFait: (message: string) => void }) {
  const { donnees, recharger } = useDonnees<(Omit<DemandePretVue, 'etat'> & { etat: 'ACCORDE' | 'REFUSE' })[]>(
    '/api/rh/demandes-pret/revisables',
  )
  const [aRevoir, setARevoir] = useState<{ id: number; agent: string; montant: number; accorde: boolean } | null>(null)
  const [motif, setMotif] = useState('')
  if (!donnees || donnees.length === 0) return null
  return (
    <section aria-label="Décisions du DGA">
      <h2>Décisions du DGA</h2>
      <p className="discret">Vous pouvez revenir sur une décision, avec un motif écrit.</p>
      <table className="tableau">
        <thead>
          <tr>
            <th>Agent</th>
            <th>Prêt</th>
            <th>Décision</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {donnees.map((d) => (
            <tr key={d.id}>
              <td>{d.agent}</td>
              <td>
                {montantGourdes(d.montant)}, {montantGourdes(d.mensualite)} par mois
              </td>
              <td>
                {d.etat === 'ACCORDE' ? 'Accordé' : 'Refusé'} par {d.decidePar}
                {d.decideLe && ` le ${dateHeureFr(d.decideLe)}`}
              </td>
              <td>
                <button
                  className="lien"
                  onClick={() => {
                    setMotif('')
                    setARevoir({ id: d.id, agent: d.agent, montant: d.montant, accorde: d.etat === 'ACCORDE' })
                  }}
                >
                  {d.etat === 'ACCORDE' ? 'Refuser finalement' : 'Accorder finalement'}
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {aRevoir && (
        <FormulaireRubrique
          titre={`Revenir sur la décision pour ${aRevoir.agent} ?`}
          libelle={aRevoir.accorde ? 'Refuser le prêt' : 'Accorder le prêt'}
          demande={false}
          onFermer={() => setARevoir(null)}
          envoyer={async () => {
            await api.post(`/api/rh/demandes-pret/${aRevoir.id}/revision`, { motif: motif.trim() })
            onFait(`Décision revue pour ${aRevoir.agent} : prêt ${aRevoir.accorde ? 'refusé' : 'accordé'}.`)
            setARevoir(null)
            recharger()
          }}
        >
          <Intro icone="alerte" teinte="brique" titre={montantGourdes(aRevoir.montant)}>
            {aRevoir.accorde
              ? 'Le prêt accordé par le DGA sera refusé, et la retenue sur le salaire cessera.'
              : "Le prêt refusé par le DGA sera accordé à la date d'aujourd'hui."}{' '}
            L'agent et le DGA seront notifiés.
          </Intro>
          <label>
            <span>
              Motif <Requis />
            </span>
            <textarea required maxLength={500} rows={3} value={motif} onChange={(e) => setMotif(e.target.value)} />
          </label>
        </FormulaireRubrique>
      )}
    </section>
  )
}

/** Réponse à une demande de prêt ; un refus demande un motif. */
function Reponse({
  demande,
  accorder,
  onFermer,
  onFait,
}: {
  demande: DemandePretVue
  accorder: boolean
  onFermer: () => void
  onFait: () => void
}) {
  const [motif, setMotif] = useState('')
  return (
    <FormulaireRubrique
      titre={accorder ? `Accorder le prêt de ${demande.agent} ?` : `Refuser le prêt de ${demande.agent} ?`}
      libelle={accorder ? 'Accorder le prêt' : 'Refuser le prêt'}
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/demandes-pret/${demande.id}/decision`, {
          accorder,
          motifRefus: accorder ? null : motif.trim(),
        })
        onFait()
      }}
    >
      <Intro icone="banque" teinte={accorder ? 'violet' : 'brique'} titre={montantGourdes(demande.montant)}>
        {!accorder
          ? "L'agent recevra ce motif dans sa notification."
          : demande.etat === 'DEMANDE'
            ? 'La demande passera ensuite à la Direction générale, qui décide en dernier.'
            : `${montantGourdes(demande.mensualite)} seront retenus chaque mois sur le salaire, à partir du mois prochain.`}
      </Intro>
      {!accorder && (
        <label>
          <span>
            Motif du refus <Requis />
          </span>
          <textarea required maxLength={500} rows={3} value={motif} onChange={(e) => setMotif(e.target.value)} />
        </label>
      )}
    </FormulaireRubrique>
  )
}
