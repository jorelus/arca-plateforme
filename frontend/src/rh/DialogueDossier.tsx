import { useState, type FormEvent, type ReactNode } from 'react'
import Dialogue from '../composants/Dialogue.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { messageErreur } from '../composants/outils.ts'
import type { DroitsDossier } from './familleCarriere.ts'

/** Formulaire en fenêtre d'une rubrique du dossier : erreur du serveur, motif d'une demande, boutons. */
export function FormulaireRubrique({
  titre,
  libelle,
  demande,
  onFermer,
  envoyer,
  children,
}: {
  titre: string
  libelle: string
  /** true : la saisie part comme demande de modification, avec un motif facultatif. */
  demande: boolean
  onFermer: () => void
  envoyer: (motif: string | null) => Promise<void>
  children: ReactNode
}) {
  const [motif, setMotif] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  // Envoie la saisie ; en cas d'erreur, la fenêtre reste ouverte avec la saisie.
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setEnCours(true)
    try {
      await envoyer(motif.trim() || null)
    } catch (ex) {
      setErreur(messageErreur(ex))
      setEnCours(false)
    }
  }
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        {children}
        {demande && (
          <label>
            Motif de la demande (facultatif)
            <textarea value={motif} maxLength={500} rows={2} onChange={(e) => setMotif(e.target.value)} />
          </label>
        )}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" disabled={enCours}>
            {enCours ? 'Envoi…' : demande ? 'Envoyer la demande' : libelle}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Confirmation du retrait d'une ligne saisie par erreur. */
export function ConfirmationRetrait({
  titre,
  objet,
  children,
  onFermer,
  retirer,
}: {
  titre: string
  objet: string
  children: ReactNode
  onFermer: () => void
  retirer: () => Promise<void>
}) {
  const [erreur, setErreur] = useState<string | null>(null)
  return (
    <Dialogue titre={titre} onFermer={onFermer} agrandissable={false}>
      <Intro icone="alerte" teinte="brique" titre={objet}>
        {children}
      </Intro>
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
      <div className="actions">
        <button type="button" className="secondaire" onClick={onFermer}>
          Annuler
        </button>
        <button type="button" onClick={() => retirer().catch((ex) => setErreur(messageErreur(ex)))}>
          Retirer
        </button>
      </div>
    </Dialogue>
  )
}

/** Modifier (ou demander une modification) et retirer une ligne, selon les droits ; rien en lecture seule. */
export function ActionsLigne({
  droits,
  onModifier,
  onRetirer,
}: {
  droits?: DroitsDossier
  onModifier: () => void
  onRetirer: () => void
}) {
  if (!droits?.modifier && !droits?.proposer && !droits?.supprimer) return null
  return (
    <div className="frise-actions">
      {(droits.modifier || droits.proposer) && (
        <button className="lien" onClick={onModifier}>
          {droits.modifier ? 'Modifier' : 'Demander une modification'}
        </button>
      )}{' '}
      {droits.supprimer && (
        <button className="lien" onClick={onRetirer}>
          Retirer
        </button>
      )}
    </div>
  )
}
