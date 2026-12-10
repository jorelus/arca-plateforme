import { useState } from 'react'
import { initiales } from './outilsPhoto.ts'

/**
 * Photo d'un agent (D-56), ou ses initiales s'il n'en a pas. `version` change à chaque nouvelle
 * photo : le navigateur ne garde pas l'ancienne.
 */
export default function Photo({
  id,
  prenom,
  nom,
  version,
  taille = 56,
  adresse,
}: {
  id: number
  prenom: string
  nom: string
  version: number | null
  taille?: number
  /** Adresse de l'image, sans la version ; par défaut celle du compte. */
  adresse?: string
}) {
  const [echec, setEchec] = useState(false)
  const style = { width: taille, height: taille, fontSize: Math.round(taille / 2.6) }
  if (version === null || echec) {
    return (
      <span className="photo photo-initiales" style={style} aria-hidden="true">
        {initiales(prenom, nom)}
      </span>
    )
  }
  return (
    <img
      className="photo"
      style={style}
      src={`${adresse ?? `/api/utilisateurs/${id}/photo`}?v=${version}`}
      alt={`Photo de ${prenom} ${nom}`}
      onError={() => setEchec(true)}
    />
  )
}
