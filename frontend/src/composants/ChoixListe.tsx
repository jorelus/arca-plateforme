import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { Requis } from './Formulaire.tsx'
import { correspond } from './recherche.ts'

export interface OptionListe {
  id: number
  libelle: string
  /** Précision affichée à droite : direction, fonction… */
  detail?: string | null
  /** Pourquoi cette ligne ne peut pas être choisie. */
  empechement?: string
}

/** Choix dans une longue liste avec un seul champ : elle s'ouvre au clic et se réduit quand on tape. */
export default function ChoixListe({
  libelle,
  options: recues,
  valeur,
  onChange,
  onRecherche,
  requis,
  erreur,
  consigne = 'Choisissez une ligne dans la liste.',
  vide = 'Aucun résultat.',
  saisieInitiale = '',
}: {
  libelle: string
  /** `null` pendant le chargement. */
  options: OptionListe[] | null
  valeur: number | null
  onChange: (id: number | null) => void
  /** À fournir si le serveur filtre lui-même ; sinon la liste est filtrée ici. */
  onRecherche?: (texte: string) => void
  requis: boolean
  erreur?: string | null
  /** Message quand le texte tapé n'a pas été choisi dans la liste. */
  consigne?: string
  /** Message quand rien ne correspond. */
  vide?: string
  /** Texte affiché quand une valeur est déjà choisie à l'ouverture. */
  saisieInitiale?: string
}) {
  const [saisie, setSaisie] = useState(saisieInitiale)
  const [ouvert, setOuvert] = useState(false)
  const [actif, setActif] = useState(-1)
  const champ = useRef<HTMLInputElement>(null)
  const liste = useRef<HTMLUListElement>(null)
  const id = useId()
  // Une fois le choix fait, la liste entière revient : on peut changer d'avis sans tout effacer.
  const options =
    onRecherche || valeur != null ? recues : (recues?.filter((o) => correspond(saisie.trim(), o.libelle, o.detail)) ?? null)

  // Un texte tapé sans être choisi dans la liste ne désigne rien.
  useEffect(() => {
    champ.current?.setCustomValidity(valeur == null && saisie.trim() ? consigne : '')
  }, [valeur, saisie, consigne])
  useEffect(() => {
    liste.current?.children[actif]?.scrollIntoView?.({ block: 'nearest' })
  }, [actif])

  const choisir = (o: OptionListe) => {
    if (o.empechement) return
    setSaisie(o.libelle)
    onRecherche?.('')
    onChange(o.id)
    setOuvert(false)
  }
  const ouvrir = () => {
    setActif(-1)
    setOuvert(true)
  }
  // Flèches pour parcourir la liste, Entrée pour choisir, Échap pour la fermer sans fermer la fenêtre.
  const clavier = (e: KeyboardEvent) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (!ouvert) return ouvrir()
      const total = options?.length ?? 0
      if (total) setActif((i) => (e.key === 'ArrowDown' ? (i + 1) % total : i <= 0 ? total - 1 : i - 1))
    } else if (e.key === 'Enter' && ouvert) {
      e.preventDefault()
      const o = options?.[actif]
      if (o) choisir(o)
    } else if (e.key === 'Escape' && ouvert) {
      e.stopPropagation()
      setOuvert(false)
    }
  }
  return (
    <div className="choix-liste">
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
          aria-activedescendant={ouvert && options?.[actif] ? `${id}-${options[actif].id}` : undefined}
          autoComplete="off"
          placeholder={requis ? 'Choisir' : 'Aucun'}
          required={requis}
          value={saisie}
          onClick={ouvrir}
          onKeyDown={clavier}
          onBlur={() => setOuvert(false)}
          onChange={(e) => {
            setSaisie(e.target.value)
            onRecherche?.(e.target.value.trim())
            if (valeur != null) onChange(null)
            ouvrir()
          }}
        />
      </label>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {ouvert && options && (
        // Garder le curseur dans le champ : sinon la liste se fermerait avant le clic.
        <ul ref={liste} id={id} role="listbox" aria-label={libelle} onMouseDown={(e) => e.preventDefault()}>
          {options.map((o, i) => (
            <li
              key={o.id}
              id={`${id}-${o.id}`}
              role="option"
              aria-selected={o.id === valeur}
              aria-disabled={!!o.empechement}
              className={i === actif ? 'actif' : undefined}
              onClick={() => choisir(o)}
            >
              {o.libelle}
              <span className="discret">{o.empechement ?? o.detail}</span>
            </li>
          ))}
          {options.length === 0 && (
            <li role="presentation" className="discret">
              {vide}
            </li>
          )}
        </ul>
      )}
    </div>
  )
}
