import { enArbre } from './outils.ts'
import type { EntiteVue } from './types.ts'

/** Liste déroulante de l'organigramme pour le module RH. */
export default function ChoixEntite({
  entites,
  valeur,
  onChange,
  libelle,
  videAutorise,
  libelleVide = '— Choisir —',
}: {
  entites: EntiteVue[]
  valeur: number | null
  onChange: (id: number | null) => void
  libelle: string
  videAutorise?: boolean
  libelleVide?: string
}) {
  return (
    <label>
      {libelle}
      <select
        value={valeur ?? ''}
        onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))}
        required={!videAutorise}
      >
        <option value="">{libelleVide}</option>
        {enArbre(entites).map(({ entite, niveau }) => (
          <option key={entite.id} value={entite.id}>
            {'  '.repeat(niveau) + entite.libelle}
          </option>
        ))}
      </select>
    </label>
  )
}
