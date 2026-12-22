import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { dateHeureFr, useDonnees } from '../composants/outils.ts'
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
}

/** Prêts internes demandés par les agents : la DRH répond d'abord, puis le DG ou le DGA. */
export default function PageDemandesPret() {
  const decideDg = useAuth().aPermission('RH_PRET_DECIDER')
  const { donnees, erreur, recharger } = useDonnees<DemandePretVue[]>('/api/rh/demandes-pret')
  const [reponse, setReponse] = useState<{ demande: DemandePretVue; accorder: boolean } | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Prêts internes à décider</h1>
          <p className="discret sous-titre">
            Prêts de l'ARCA, sans intérêt, remboursés par une retenue sur le salaire. La DRH répond, puis le DG ou le DGA.
          </p>
        </div>
        {donnees && donnees.length > 0 && <span className="pastille pastille-attente">{donnees.length} en attente</span>}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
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
          </header>
          <p>
            <strong>{montantGourdes(d.montant)}</strong>, remboursés à raison de{' '}
            <strong>{montantGourdes(d.mensualite)}</strong> par mois pendant {Math.ceil(d.montant / d.mensualite)} mois.
          </p>
          {d.retenue && (
            <p className="discret">
              {d.retenue.net === null
                ? "Le salaire n'est pas renseigné au dossier."
                : `Salaire mensuel après cette retenue : ${montantGourdes(d.retenue.net - d.mensualite)}, au lieu de ${montantGourdes(d.retenue.net)} aujourd'hui, hors primes.`}
            </p>
          )}
          <div className="actions">
            <button
              className="secondaire bouton-danger"
              onClick={() => setReponse({ demande: d, accorder: false })}
            >
              Refuser
            </button>
            <button onClick={() => setReponse({ demande: d, accorder: true })}>Accorder</button>
          </div>
        </article>
      ))}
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
                  ? `Accord donné pour ${demande.agent} : la demande passe au DG ou au DGA.`
                  : `Prêt accordé à ${demande.agent}.`,
            )
            setReponse(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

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
            ? 'La demande passera ensuite au DG ou au DGA, qui décide en dernier.'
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
