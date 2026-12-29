import { useState } from 'react'
import { Champ } from './Champs.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import type { Personne } from './personne.ts'

/** Choix d'une personne : la liste des agents d'abord, un nom libre seulement pour quelqu'un d'extérieur. */
export default function ChoixPersonne({
  libelle,
  valeur: p,
  onChange,
  requis = false,
  url,
}: {
  libelle: string
  valeur: Personne
  onChange: (p: Personne) => void
  requis?: boolean
  /** Recherche des agents, quand ce n'est pas celle des véhicules. */
  url?: string
}) {
  // Le nom déjà enregistré s'affiche dans la liste sans attendre une recherche.
  const [connu] = useState(p.exterieure ? undefined : p.nom)
  return (
    <div>
      {p.exterieure ? (
        <Champ libelle={`${libelle} : nom complet`} required={requis} maxLength={150} valeur={p.nom} onChange={(nom) => onChange({ ...p, nom })} />
      ) : (
        <ChoixAgent libelle={libelle} url={url} nomActuel={p.agentId != null ? connu : undefined} valeur={p.agentId} onChange={(agentId) => onChange({ ...p, agentId })} requis={requis} />
      )}
      <label className="case">
        <input type="checkbox" checked={p.exterieure} onChange={(e) => onChange({ agentId: null, nom: '', exterieure: e.target.checked })} />
        Personne sans dossier du personnel
      </label>
    </div>
  )
}
