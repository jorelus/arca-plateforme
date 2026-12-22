import { useState } from 'react'
import { useDonnees } from '../composants/outils.ts'
import type { AgentChoix } from './types.ts'

/** Recherche puis choix d'un agent en activité. */
export default function ChoixAgent({
  libelle,
  valeur,
  onChange,
  requis,
}: {
  libelle: string
  valeur: number | null
  onChange: (id: number | null) => void
  requis: boolean
}) {
  const [recherche, setRecherche] = useState('')
  const { donnees: agents } = useDonnees<AgentChoix[]>(`/api/vehicules/agents?q=${encodeURIComponent(recherche.trim())}`)
  return (
    <>
      <label>
        Rechercher un agent (nom ou matricule)
        <input type="search" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
      </label>
      <label>
        {libelle}
        <select value={valeur ?? ''} required={requis} onChange={(e) => onChange(e.target.value ? Number(e.target.value) : null)}>
          <option value="">{requis ? '— Choisir —' : '— Aucun —'}</option>
          {agents?.map((a) => (
            <option key={a.id} value={a.id}>
              {a.nomComplet} ({a.matricule}){a.direction ? ` – ${a.direction}` : ''}
            </option>
          ))}
        </select>
      </label>
    </>
  )
}
