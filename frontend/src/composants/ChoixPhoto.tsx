import { useRef, useState } from 'react'
import { api } from '../api/client.ts'
import { messageErreur } from './outils.ts'
import Photo from './Photo.tsx'
import { preparerPhoto } from './outilsPhoto.ts'

/**
 * Photo d'un agent avec ses boutons « Changer la photo » et « Retirer la photo ». `url` vaut
 * `/api/profil/photo` pour soi-même, `/api/utilisateurs/{id}/photo` pour un administrateur.
 */
export default function ChoixPhoto({
  id,
  prenom,
  nom,
  version,
  url,
  modifiable,
  onModifiee,
  image,
  aide = "Visible de tous les agents sur l'organigramme de l'ARCA.",
}: {
  id: number
  prenom: string
  nom: string
  version: number | null
  url: string
  modifiable: boolean
  onModifiee: () => void
  /** Adresse de l'image si elle diffère de celle du compte. */
  image?: string
  aide?: string
}) {
  const champ = useRef<HTMLInputElement>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)

  // Exécute l'envoi ou le retrait, puis prévient la page que la photo a changé.
  const agir = async (action: () => Promise<unknown>) => {
    setErreur(null)
    setEnvoi(true)
    try {
      await action()
      onModifiee()
    } catch (e) {
      setErreur(messageErreur(e))
    } finally {
      setEnvoi(false)
    }
  }

  return (
    <div className="choix-photo">
      <Photo id={id} prenom={prenom} nom={nom} version={version} taille={96} adresse={image} />
      {modifiable && (
        <div>
          <input
            ref={champ}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            aria-label="Fichier de la photo"
            hidden
            onChange={(e) => {
              const f = e.target.files?.[0]
              e.target.value = ''
              if (f) agir(async () => api.televerser(url, await preparerPhoto(f)))
            }}
          />
          <button type="button" className="secondaire" disabled={envoi} onClick={() => champ.current?.click()}>
            {version === null ? 'Ajouter une photo' : 'Changer la photo'}
          </button>
          {version !== null && (
            <button type="button" className="lien" disabled={envoi} onClick={() => agir(() => api.supprimer(url))}>
              Retirer la photo
            </button>
          )}
          {aide && <p className="discret">{aide}</p>}
          {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        </div>
      )}
    </div>
  )
}
