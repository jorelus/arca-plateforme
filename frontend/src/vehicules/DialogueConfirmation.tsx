import { useState } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur } from '../composants/outils.ts'
import { Texte } from './Champs.tsx'

/** Confirme une suppression ou une décision, avec un motif si on le demande. */
export default function DialogueConfirmation({
  titre,
  message,
  bouton,
  url,
  corps,
  suppression = false,
  motif,
  onFermer,
  onFait,
}: {
  titre: string
  message: string
  bouton: string
  url: string
  /** Corps à envoyer à la place du motif. */
  corps?: unknown
  /** true : DELETE ; sinon POST avec le motif dans « texte ». */
  suppression?: boolean
  motif?: 'obligatoire' | 'facultatif'
  onFermer: () => void
  onFait: () => void
}) {
  const [texte, setTexte] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  return (
    <Dialogue titre={titre} onFermer={onFermer} agrandissable={false}>
      <form
        onSubmit={async (e) => {
          e.preventDefault()
          setErreur(null)
          setEnvoi(true)
          try {
            await (suppression ? api.supprimer(url) : api.post(url, corps ?? { texte: texte.trim() || null }))
            onFait()
          } catch (ex) {
            setErreur(messageErreur(ex))
            setEnvoi(false)
          }
        }}
      >
        <p>{message}</p>
        {motif && (
          <Texte
            libelle={motif === 'obligatoire' ? 'Motif' : 'Commentaire (facultatif)'}
            requis={motif === 'obligatoire'}
            valeur={texte}
            onChange={setTexte}
          />
        )}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Retour
          </button>
          <button type="submit" disabled={envoi}>
            {bouton}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
