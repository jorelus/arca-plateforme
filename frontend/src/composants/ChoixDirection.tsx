import type { DirectionVue } from '../administration/types.ts'
import { ordonnerEnArbre } from './arbre.ts'

/** Liste déroulante de l'organigramme, en retrait selon le niveau. */
export default function ChoixDirection({
  directions,
  valeur,
  onChange,
  libelle,
  videAutorise,
  libelleVide = '— Choisir —',
  filtre,
}: {
  directions: DirectionVue[]
  valeur: number | null
  onChange: (id: number | null) => void
  libelle: string
  videAutorise?: boolean
  libelleVide?: string
  filtre?: (d: DirectionVue) => boolean
}) {
  const ordonnees = ordonnerEnArbre(directions.filter((d) => d.actif))
  return (
    <label>
      {libelle}
      <select
        value={valeur ?? ''}
        onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))}
        required={!videAutorise}
      >
        <option value="">{libelleVide}</option>
        {ordonnees.map(({ direction, niveau }) => (
          <option key={direction.id} value={direction.id} disabled={filtre ? !filtre(direction) : false}>
            {'  '.repeat(niveau) + direction.libelle + ` (${direction.code})`}
          </option>
        ))}
      </select>
    </label>
  )
}
