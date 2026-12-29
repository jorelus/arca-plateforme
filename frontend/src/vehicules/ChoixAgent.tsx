import { useState } from 'react'
import ChoixListe from '../composants/ChoixListe.tsx'
import { useDonnees } from '../composants/outils.ts'
import type { AgentChoix } from './types.ts'

/** Choix d'un agent en activité dans un seul champ ; le serveur cherche par nom ou matricule. */
export default function ChoixAgent({
  libelle,
  valeur,
  onChange,
  requis,
  empechement,
  url = '/api/vehicules/agents',
  nomActuel,
}: {
  libelle: string
  valeur: number | null
  onChange: (id: number | null) => void
  requis: boolean
  /** Pourquoi cet agent ne peut pas être choisi. */
  empechement?: (id: number) => string | undefined
  /** Adresse de recherche des agents : chaque module a la sienne, selon ses droits. */
  url?: string
  /** Nom de l'agent déjà choisi, affiché dès l'ouverture. */
  nomActuel?: string
}) {
  const [recherche, setRecherche] = useState('')
  const { donnees: agents, erreur } = useDonnees<AgentChoix[]>(`${url}?q=${encodeURIComponent(recherche)}`)
  return (
    <ChoixListe
      libelle={libelle}
      options={
        agents?.map((a) => ({
          id: a.id,
          libelle: `${a.nomComplet} (${a.matricule})`,
          detail: a.direction,
          empechement: empechement?.(a.id),
        })) ?? null
      }
      valeur={valeur}
      onChange={onChange}
      onRecherche={setRecherche}
      requis={requis}
      saisieInitiale={nomActuel}
      erreur={erreur}
      consigne="Choisissez un agent dans la liste."
      vide="Aucun agent trouvé."
    />
  )
}
