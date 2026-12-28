import { useState } from 'react'
import { api } from '../api/client.ts'
import { messageErreur } from '../composants/outils.ts'
import { TYPES_FICHIERS, envoyerFichiers } from './envoiFichiers.ts'
import type { FichierJoint } from './types.ts'

/** Choix de photos ou de PDF dans un formulaire ; sur un téléphone, il propose aussi l'appareil photo. */
export function ChoixFichiers({ libelle, onChange }: { libelle: string; onChange: (f: File[]) => void }) {
  return (
    <label className="pleine-largeur">
      <span>{libelle}</span>
      <input type="file" multiple accept={TYPES_FICHIERS} onChange={(e) => onChange([...(e.target.files ?? [])])} />
      <span className="aide">JPEG, PNG ou PDF, 10 Mo au plus par fichier.</span>
    </label>
  )
}

/** Fichiers d'un dossier ou d'un papier : aperçu, téléchargement, ajout et retrait. `url` : adresse de la liste. */
export function FichiersJoints({
  url,
  urlAjout = url,
  fichiers,
  vide,
  ajouter,
  retirer,
  onChange,
}: {
  url: string
  /** Adresse d'envoi, si elle diffère de celle de la liste. */
  urlAjout?: string
  fichiers: FichierJoint[]
  vide: string
  /** Libellé du champ d'ajout ; absent quand on ne peut pas ajouter. */
  ajouter?: string
  retirer: boolean
  onChange: () => void
}) {
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  // Exécute un ajout ou un retrait, puis relit la liste même en cas d'échec.
  const agir = async (action: () => Promise<unknown>) => {
    setErreur(null)
    setEnvoi(true)
    try {
      await action()
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnvoi(false)
      onChange()
    }
  }
  return (
    <>
      {fichiers.length === 0 && <p className="discret">{vide}</p>}
      <ul className="photos-incident">
        {fichiers.map((f) => {
          const adresse = `${url}/${f.id}`
          return (
            <li key={f.id}>
              <a href={adresse} target="_blank" rel="noreferrer">
                {f.typeMime === 'application/pdf' ? f.nom : <img src={adresse} alt={f.nom} loading="lazy" />}
              </a>
              <a href={adresse} download={f.nom} aria-label={`Télécharger ${f.nom}`}>
                Télécharger
              </a>
              {retirer && f.retirable !== false && (
                <button type="button" className="lien" disabled={envoi} onClick={() => agir(() => api.supprimer(adresse))}>
                  Retirer
                </button>
              )}
            </li>
          )
        })}
      </ul>
      {ajouter && (
        <label>
          <span>{ajouter}</span>
          <input
            type="file"
            multiple
            disabled={envoi}
            accept={TYPES_FICHIERS}
            onChange={(e) => {
              const choisis = [...(e.target.files ?? [])]
              e.target.value = ''
              if (choisis.length > 0) agir(() => envoyerFichiers(urlAjout, choisis))
            }}
          />
          <span className="aide">{envoi ? 'Envoi en cours…' : 'JPEG, PNG ou PDF, 10 Mo au plus par fichier.'}</span>
        </label>
      )}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
    </>
  )
}
