import { Requis } from './Formulaire.tsx'
import { dateHeureFr } from './outils.ts'

/** Signature du dossier RH et photo de l'agent, montrées à celui qui remet. */
export interface ModeleSignature {
  agentId: number
  signatureId: number | null
  signature: string | null
  enregistreeLe: string | null
  photo: string | null
}

export interface AvisSignature {
  comparaison: 'CONFORME' | 'A_VERIFIER' | null
  motif: string
}

/**
 * Celui qui remet compare la signature qui vient d'être tracée à celle du dossier. SIGA ne décide jamais à sa place : une
 * petite différence est normale (Orelus, 28 déc. 2026).
 */
export default function ComparaisonSignature({
  modele: m,
  avis,
  onChange,
}: {
  modele: ModeleSignature
  avis: AvisSignature
  onChange: (a: AvisSignature) => void
}) {
  const photo = m.photo && <img className="comparaison-photo" src={m.photo} alt="Photo de l'agent" />
  if (!m.signature) {
    return (
      <div className="comparaison-signature pleine-largeur">
        {photo}
        <p className="aide">La RH n'a pas encore enregistré la signature de cet agent : vérifiez son badge et sa photo.</p>
      </div>
    )
  }
  const doute = avis.comparaison === 'A_VERIFIER'
  return (
    <div className="pleine-largeur">
      <div className="comparaison-signature">
        {photo}
        <figure>
          <img src={m.signature} alt="Signature du dossier" />
          <figcaption className="discret">Signature du dossier, enregistrée le {dateHeureFr(m.enregistreeLe)}</figcaption>
        </figure>
      </div>
      <fieldset className="choix-avis">
        <legend>
          À vous de comparer : est-ce la même signature ? <Requis />
        </legend>
        <label className="case">
          <input type="radio" name="comparaison" required checked={avis.comparaison === 'CONFORME'} onChange={() => onChange({ ...avis, comparaison: 'CONFORME' })} />
          Oui, une petite différence est normale
        </label>
        <label className="case">
          <input type="radio" name="comparaison" checked={doute} onChange={() => onChange({ ...avis, comparaison: 'A_VERIFIER' })} />
          J'ai un doute
        </label>
      </fieldset>
      {doute && (
        <>
          <p className="alerte alerte-attention">
            Effacez le cadre, faites signer une deuxième fois et vérifiez le badge et la photo. Si le doute reste, fermez cette
            fenêtre et ne remettez rien. Si vous devez quand même remettre, écrivez pourquoi : la remise sera marquée « Signature à
            vérifier » et le directeur administratif sera prévenu.
          </p>
          <label>
            <span>
              Pourquoi remettre malgré le doute ? <Requis />
            </span>
            <textarea required maxLength={500} rows={2} value={avis.motif} onChange={(e) => onChange({ ...avis, motif: e.target.value })} />
          </label>
        </>
      )}
    </div>
  )
}
