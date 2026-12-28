/** Champ téléphone : pays (indicatif) puis numéro. */
import { useState } from 'react'
import { INDICATIFS, decouperTelephone, formaterNumero } from './formats.ts'

/** Téléphone en deux parties : l'indicatif du pays et le numéro. */
export default function ChampTelephone({
  libelle,
  valeur,
  onChange,
}: {
  libelle: string
  valeur: string
  onChange: (v: string) => void
}) {
  // Le pays reste choisi même tant que le numéro est vide (la valeur stockée est alors vide).
  const [pays, setPays] = useState(() => decouperTelephone(valeur).pays)
  const { numero } = decouperTelephone(valeur)
  const code = INDICATIFS.find((i) => i.pays === pays)!.code
  const composer = (p: string, n: string) => {
    const c = INDICATIFS.find((i) => i.pays === p)!.code
    onChange(n.trim() === '' ? '' : `${c} ${n}`)
  }
  return (
    <fieldset className="champ-telephone">
      <legend>{libelle}</legend>
      <select aria-label={`${libelle} : pays`} value={pays} onChange={(e) => {
        setPays(e.target.value)
        composer(e.target.value, formaterNumero(e.target.value, numero))
      }}>
        {INDICATIFS.map((i) => (
          <option key={i.pays} value={i.pays}>
            {i.pays} ({i.code})
          </option>
        ))}
      </select>
      <input
        aria-label={`${libelle} : numéro`}
        inputMode="tel"
        placeholder={code === '+509' ? '3712-3456' : 'numéro'}
        pattern={code === '+509' ? '\\d{4}-\\d{4}' : '\\d[\\d -]{4,18}\\d'}
        title={code === '+509' ? 'Huit chiffres : 3712-3456' : 'Le numéro, sans l’indicatif'}
        value={numero}
        onChange={(e) => composer(pays, formaterNumero(pays, e.target.value))}
      />
    </fieldset>
  )
}
