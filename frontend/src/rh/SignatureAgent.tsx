import { useState } from 'react'
import { api } from '../api/client.ts'
import CadreSignature from '../composants/CadreSignature.tsx'
import { CarteFiche } from '../composants/Fiche.tsx'
import { Requis } from '../composants/Formulaire.tsx'
import { dateHeureFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import type { DroitsDossier } from './familleCarriere.ts'

interface SignatureVue {
  id: number
  image: string
  motif: string | null
  enregistreeLe: string
  /** Vide pour la signature en cours. */
  remplaceeLe: string | null
}

/** Signature de l'agent, tracée le jour de la photo de badge (Orelus, 28 déc. 2026), et ses anciennes signatures. */
export default function SignatureAgent({ agentId, droits }: { agentId: number; droits?: DroitsDossier }) {
  const url = `/api/rh/agents/${agentId}/signatures`
  const { donnees, erreur, recharger } = useDonnees<SignatureVue[]>(url)
  const [ouvert, setOuvert] = useState(false)
  const courante = donnees?.find((s) => !s.remplaceeLe)
  const anciennes = donnees?.filter((s) => s.remplaceeLe) ?? []
  const peut = donnees && (courante ? droits?.modifier : droits?.gerer)
  return (
    <CarteFiche titre="Signature" icone="document" teinte="ambre" sousTitre="Tracée le jour de la photo de badge">
      <div className="signature-agent">
        {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
        {donnees && !courante && <p className="non-renseigne">Pas encore enregistrée</p>}
        {courante && (
          <>
            <img src={courante.image} alt="Signature de l'agent" />
            <p className="discret">Enregistrée le {dateHeureFr(courante.enregistreeLe)}</p>
          </>
        )}
        {peut && (
          <button className="secondaire" onClick={() => setOuvert(true)}>
            {courante ? 'Remplacer la signature' : 'Enregistrer la signature'}
          </button>
        )}
        {anciennes.length > 0 && (
          <details>
            <summary>Anciennes signatures ({anciennes.length})</summary>
            {anciennes.map((s) => (
              <figure key={s.id}>
                <img src={s.image} alt={`Signature remplacée le ${dateHeureFr(s.remplaceeLe)}`} />
                <figcaption className="discret">
                  Du {dateHeureFr(s.enregistreeLe)} au {dateHeureFr(s.remplaceeLe)}
                </figcaption>
              </figure>
            ))}
          </details>
        )}
      </div>
      {ouvert && (
        <DialogueEnregistrer
          url={url}
          remplace={!!courante}
          onFermer={() => setOuvert(false)}
          onFait={() => {
            setOuvert(false)
            recharger()
          }}
        />
      )}
    </CarteFiche>
  )
}

/** L'agent signe devant la RH, sur la tablette ou l'écran. */
function DialogueEnregistrer({ url, remplace, onFermer, onFait }: { url: string; remplace: boolean; onFermer: () => void; onFait: () => void }) {
  const [image, setImage] = useState<string | null>(null)
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={remplace ? 'Remplacer la signature' : 'Enregistrer la signature'}
      icone="document"
      teinte="ambre"
      intro="L'agent signe lui-même, comme sur ses papiers. Cette signature servira à la réception des bons, des articles du stock et des biens."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(url, { image, motif: motif || null })
        onFait()
      }}
    >
      <CadreSignature onChange={setImage} />
      {remplace && (
        <label className="pleine-largeur">
          <span>
            Pourquoi changer ? <Requis />
          </span>
          <input required maxLength={300} value={motif} onChange={(e) => setMotif(e.target.value)} />
          <span className="aide">L'ancienne signature reste au dossier, pour les remises déjà signées.</span>
        </label>
      )}
    </FormulaireDialogue>
  )
}
