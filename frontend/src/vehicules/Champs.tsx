import type { InputHTMLAttributes } from 'react'
import { Requis } from '../composants/Formulaire.tsx'

type Attributs = Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'>

/** Champ de saisie avec son libellé. */
export function Champ({
  libelle,
  valeur,
  onChange,
  aide,
  ...attributs
}: { libelle: string; valeur: string; onChange: (v: string) => void; aide?: string } & Attributs) {
  return (
    <label>
      <span>
        {libelle}
        {attributs.required && <Requis />}
      </span>
      <input {...attributs} value={valeur} onChange={(e) => onChange(e.target.value)} />
      {aide && <span className="aide">{aide}</span>}
    </label>
  )
}

/** Champ de texte sur plusieurs lignes. */
export function Texte({
  libelle,
  valeur,
  onChange,
  requis,
  max = 500,
  aide,
}: {
  libelle: string
  valeur: string
  onChange: (v: string) => void
  requis?: boolean
  max?: number
  aide?: string
}) {
  return (
    <label className="pleine-largeur">
      <span>
        {libelle}
        {requis && <Requis />}
      </span>
      <textarea rows={3} value={valeur} required={requis} maxLength={max} onChange={(e) => onChange(e.target.value)} />
      {aide && <span className="aide">{aide}</span>}
    </label>
  )
}

/** Liste déroulante à partir d'une table de libellés. */
export function Choix<T extends string>({
  libelle,
  valeur,
  onChange,
  libelles,
  vide,
  requis = true,
}: {
  libelle: string
  valeur: T | ''
  onChange: (v: T) => void
  libelles: Partial<Record<T, string>>
  /** Libellé du choix vide ; sans lui, une valeur est toujours choisie. */
  vide?: string
  requis?: boolean
}) {
  return (
    <label>
      <span>
        {libelle}
        {requis && <Requis />}
      </span>
      <select value={valeur} required={requis} onChange={(e) => onChange(e.target.value as T)}>
        {vide && <option value="">{vide}</option>}
        {(Object.entries(libelles) as [T, string][]).map(([cle, l]) => (
          <option key={cle} value={cle}>
            {l}
          </option>
        ))}
      </select>
    </label>
  )
}
