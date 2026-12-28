import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { Requis } from '../composants/Formulaire.tsx'
import { useDonnees } from '../composants/outils.ts'
import type { AgentChoix } from './types.ts'

const nommer = (a: AgentChoix) => `${a.nomComplet} (${a.matricule})`

/** Choix d'un agent en activité dans un seul champ : la liste s'ouvre au clic et se réduit quand on tape un nom. */
export default function ChoixAgent({
  libelle,
  valeur,
  onChange,
  requis,
  empechement,
  adresse = '/api/vehicules/agents',
}: {
  libelle: string
  valeur: number | null
  onChange: (id: number | null) => void
  requis: boolean
  /** Pourquoi cet agent ne peut pas être choisi. */
  empechement?: (id: number) => string | undefined
  /** Recherche des agents : chaque module a la sienne, ouverte à ses propres droits. */
  adresse?: string
}) {
  const [saisie, setSaisie] = useState('')
  const [ouvert, setOuvert] = useState(false)
  const [actif, setActif] = useState(-1)
  const champ = useRef<HTMLInputElement>(null)
  const liste = useRef<HTMLUListElement>(null)
  const id = useId()
  const recherche = valeur == null ? saisie.trim() : ''
  const { donnees: agents, erreur } = useDonnees<AgentChoix[]>(`${adresse}?q=${encodeURIComponent(recherche)}`)

  // Un nom tapé sans être choisi dans la liste ne désigne personne.
  useEffect(() => {
    champ.current?.setCustomValidity(valeur == null && saisie.trim() ? 'Choisissez un agent dans la liste.' : '')
  }, [valeur, saisie])
  useEffect(() => {
    liste.current?.children[actif]?.scrollIntoView?.({ block: 'nearest' })
  }, [actif])

  const choisir = (a: AgentChoix) => {
    if (empechement?.(a.id)) return
    setSaisie(nommer(a))
    onChange(a.id)
    setOuvert(false)
  }
  const ouvrir = () => {
    setActif(-1)
    setOuvert(true)
  }
  const clavier = (e: KeyboardEvent) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (!ouvert) return ouvrir()
      const total = agents?.length ?? 0
      if (total) setActif((i) => (e.key === 'ArrowDown' ? (i + 1) % total : i <= 0 ? total - 1 : i - 1))
    } else if (e.key === 'Enter' && ouvert) {
      e.preventDefault()
      const a = agents?.[actif]
      if (a) choisir(a)
    } else if (e.key === 'Escape' && ouvert) {
      e.stopPropagation()
      setOuvert(false)
    }
  }
  return (
    <div className="choix-agent">
      <label>
        <span>
          {libelle}
          {requis && <Requis />}
        </span>
        <input
          ref={champ}
          role="combobox"
          aria-expanded={ouvert}
          aria-controls={id}
          aria-autocomplete="list"
          aria-activedescendant={ouvert && agents?.[actif] ? `${id}-${agents[actif].id}` : undefined}
          autoComplete="off"
          placeholder={requis ? 'Choisir' : 'Aucun'}
          required={requis}
          value={saisie}
          onClick={ouvrir}
          onKeyDown={clavier}
          onBlur={() => setOuvert(false)}
          onChange={(e) => {
            setSaisie(e.target.value)
            if (valeur != null) onChange(null)
            ouvrir()
          }}
        />
      </label>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {ouvert && agents && (
        // Garder le curseur dans le champ : sinon la liste se fermerait avant le clic.
        <ul ref={liste} id={id} role="listbox" aria-label={libelle} onMouseDown={(e) => e.preventDefault()}>
          {agents.map((a, i) => {
            const raison = empechement?.(a.id)
            return (
              <li
                key={a.id}
                id={`${id}-${a.id}`}
                role="option"
                aria-selected={a.id === valeur}
                aria-disabled={!!raison}
                className={i === actif ? 'actif' : undefined}
                onClick={() => choisir(a)}
              >
                {nommer(a)}
                <span className="discret">{raison ?? a.direction}</span>
              </li>
            )
          })}
          {agents.length === 0 && (
            <li role="presentation" className="discret">
              Aucun agent trouvé.
            </li>
          )}
        </ul>
      )}
    </div>
  )
}
