import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'

interface Badge {
  agentId: number
  matricule: string
  nom: string
  prenom: string
  poste: string | null
  entite: string | null
  codeBarreSvg: string
}

/** Badge de l'agent au format carte (85,6 × 54 mm) : photo, identité, matricule et son code-barres. */
export default function PageBadge() {
  const { id } = useParams()
  const { donnees: b, erreur } = useDonnees<Badge>(`/api/rh/agents/${id}/badge`)
  const [sansPhoto, setSansPhoto] = useState(false)
  return (
    <section>
      <div className="titre-page">
        <h1>Badge</h1>
        <div className="barre-actions">
          <Link to={`/rh/personnel/${id}`}>← Dossier</Link>
          <button onClick={() => window.print()} disabled={!b}>
            Imprimer
          </button>
        </div>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {b && (
        <div className="badge-carte" aria-label={`Badge de ${b.prenom} ${b.nom}`}>
          <div className="badge-entete">
            <img src="/logo/arca-simplifie.svg" alt="" width="28" height="28" />
            <span>Autorité de Régulation et de Contrôle des Assurances</span>
          </div>
          <div className="badge-corps">
            {sansPhoto ? (
              <div className="badge-photo badge-photo-vide">Photo</div>
            ) : (
              <img className="badge-photo" src={`/api/rh/agents/${b.agentId}/photo`} alt="" onError={() => setSansPhoto(true)} />
            )}
            <div className="badge-identite">
              <strong className="badge-nom">{b.nom.toUpperCase()}</strong>
              <span>{b.prenom}</span>
              {b.poste && <span className="badge-poste">{b.poste}</span>}
              {b.entite && <span className="badge-entite">{b.entite}</span>}
            </div>
          </div>
          <img
            className="badge-code-barres"
            src={`data:image/svg+xml;utf8,${encodeURIComponent(b.codeBarreSvg)}`}
            alt={`Code-barres ${b.matricule}`}
          />
          <div className="badge-matricule">{b.matricule}</div>
        </div>
      )}
    </section>
  )
}
