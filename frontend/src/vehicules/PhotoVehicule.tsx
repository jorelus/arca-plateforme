import { useState } from 'react'
import { api } from '../api/client.ts'
import { CarteFiche } from '../composants/Fiche.tsx'
import { messageErreur } from '../composants/outils.ts'
import { envoyerFichiers } from './envoiFichiers.ts'
import type { FicheVehicule } from './types.ts'

/** Photo du véhicule sur sa fiche ; la logistique l'ajoute, la change ou la retire. */
export default function PhotoVehicule({ vehicule: v, onChange }: { vehicule: FicheVehicule; onChange: () => void }) {
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const url = `/api/vehicules/parc/${v.id}/photo`
  // Exécute l'envoi ou le retrait de la photo et affiche l'erreur éventuelle.
  const agir = async (action: () => Promise<unknown>) => {
    setErreur(null)
    setEnvoi(true)
    try {
      await action()
      onChange()
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnvoi(false)
    }
  }
  // Serveur pas encore à jour, ou rien à montrer à qui ne peut pas en ajouter.
  if (v.photo === undefined || (!v.photo && !v.modifiable)) return null
  // L'identifiant change avec la photo : le navigateur ne garde pas l'ancienne.
  const image = v.photo && `${url}?photo=${v.photo.id}`
  return (
    <CarteFiche titre="Photo" icone="vehicule" teinte="sarcelle" libre>
      {image ? (
        <a href={image} target="_blank" rel="noreferrer">
          <img className="photo-vehicule" src={image} alt={`${v.marque} ${v.modele} ${v.immatriculation}`} />
        </a>
      ) : (
        <p className="discret">Aucune photo.</p>
      )}
      {v.modifiable && (
        <>
          <label>
            <span>{image ? 'Changer la photo' : 'Ajouter une photo'}</span>
            <input
              type="file"
              accept="image/jpeg,image/png"
              disabled={envoi}
              onChange={(e) => {
                const f = e.target.files?.[0]
                e.target.value = ''
                if (f) agir(() => envoyerFichiers(url, [f]))
              }}
            />
            {envoi && <span className="aide">Envoi en cours…</span>}
          </label>
          {image && (
            <button type="button" className="lien" disabled={envoi} onClick={() => agir(() => api.supprimer(url))}>
              Retirer la photo
            </button>
          )}
        </>
      )}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
    </CarteFiche>
  )
}
