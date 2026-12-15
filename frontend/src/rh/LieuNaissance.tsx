import { useState } from 'react'
import type { CommuneVue } from './types.ts'

/** Lieu de naissance : une commune d'Haïti, ou un texte libre pour une naissance à l'étranger. */
export interface Naissance {
  communeId: number | null
  texte: string
}

/**
 * Choix en cascade département › arrondissement › commune ; « À l'étranger » laisse saisir la ville
 * et le pays. Un ancien lieu saisi en texte libre s'affiche dans ce second mode.
 */
export default function LieuNaissance({
  communes,
  valeur,
  onChange,
}: {
  communes: CommuneVue[]
  valeur: Naissance
  onChange: (n: Naissance) => void
}) {
  const choisie = communes.find((c) => c.id === valeur.communeId)
  const [etranger, setEtranger] = useState(valeur.communeId === null && valeur.texte.trim() !== '')
  const [departement, setDepartement] = useState(choisie?.departement ?? '')
  const [arrondissement, setArrondissement] = useState(choisie?.arrondissement ?? '')
  // La liste arrive après le premier affichage : on reprend alors la commune déjà enregistrée.
  const dep = departement || choisie?.departement || ''
  const arr = arrondissement || choisie?.arrondissement || ''

  const departements = [...new Map(communes.map((c) => [c.departement, c.departementLibelle])).entries()].sort((x, y) =>
    x[1].localeCompare(y[1], 'fr'),
  )
  const arrondissements = [...new Set(communes.filter((c) => c.departement === dep).map((c) => c.arrondissement))].sort(
    (x, y) => x.localeCompare(y, 'fr'),
  )
  const listeCommunes = communes
    .filter((c) => c.departement === dep && c.arrondissement === arr)
    .sort((x, y) => x.libelle.localeCompare(y.libelle, 'fr'))

  return (
    <fieldset className="lieu-naissance">
      <legend>Lieu de naissance</legend>
      <label>
        <input
          type="radio"
          name="lieu-naissance"
          checked={!etranger}
          onChange={() => {
            setEtranger(false)
            onChange({ communeId: null, texte: '' })
          }}
        />
        En Haïti
      </label>
      <label>
        <input
          type="radio"
          name="lieu-naissance"
          checked={etranger}
          onChange={() => {
            setEtranger(true)
            setDepartement('')
            setArrondissement('')
            onChange({ communeId: null, texte: valeur.texte })
          }}
        />
        À l'étranger
      </label>
      {etranger ? (
        <label>
          Ville et pays de naissance
          <input value={valeur.texte} maxLength={100} onChange={(e) => onChange({ communeId: null, texte: e.target.value })} />
        </label>
      ) : (
        <div className="cascade-naissance">
          <label>
            Département de naissance
            <select
              value={dep}
              onChange={(e) => {
                setDepartement(e.target.value)
                setArrondissement('')
                onChange({ communeId: null, texte: '' })
              }}
            >
              <option value="">—</option>
              {departements.map(([code, libelle]) => (
                <option key={code} value={code}>
                  {libelle}
                </option>
              ))}
            </select>
          </label>
          <label>
            Arrondissement de naissance
            <select
              value={arr}
              disabled={dep === ''}
              onChange={(e) => {
                setDepartement(dep)
                setArrondissement(e.target.value)
                onChange({ communeId: null, texte: '' })
              }}
            >
              <option value="">—</option>
              {arrondissements.map((a) => (
                <option key={a} value={a}>
                  {a}
                </option>
              ))}
            </select>
          </label>
          <label>
            Commune de naissance
            <select
              value={valeur.communeId ?? ''}
              disabled={arr === ''}
              onChange={(e) => {
                setDepartement(dep)
                setArrondissement(arr)
                onChange({ communeId: e.target.value === '' ? null : Number(e.target.value), texte: '' })
              }}
            >
              <option value="">—</option>
              {listeCommunes.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.libelle}
                </option>
              ))}
            </select>
          </label>
        </div>
      )}
    </fieldset>
  )
}
