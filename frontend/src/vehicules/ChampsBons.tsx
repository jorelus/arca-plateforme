import { useState } from 'react'
import { Requis } from '../composants/Formulaire.tsx'
import { Champ } from './Champs.tsx'
import { enCoupures, htg, montantBons } from './formats.ts'
import { VALEURS_BONS } from './types.ts'

/** Saisie du nombre de bons par valeur, avec leur total. */
export default function ChampsBons({
  legende,
  nombres,
  onChange,
  solde,
  stock,
  numeros,
  onNumeros,
}: {
  legende: string
  nombres: Record<string, string>
  onChange: (nombres: Record<string, string>) => void
  /** Bons disponibles par valeur : on ne peut pas en donner plus. */
  solde?: Record<string, number>
  /** Bons de la logistique, pour les seules valeurs suivies par numéro : les autres ne sont pas limitées. */
  stock?: Record<string, number>
  /** Numéros de série choisis par valeur. */
  numeros?: Record<string, string>
  onNumeros?: (numeros: Record<string, string>) => void
}) {
  const [choisir, setChoisir] = useState(false)
  // Bons qui restent de cette valeur : dans le solde de l'entité, sinon au stock.
  const reste = (valeur: number) => (solde ? (solde[valeur] ?? 0) : stock?.[valeur])
  return (
    <fieldset className="liste-vehicules">
      <legend>
        {legende}
        <Requis />
      </legend>
      <div className="grille-bons">
        {VALEURS_BONS.map((valeur) => (
          <Champ
            key={valeur}
            libelle={htg(valeur)}
            type="number"
            min={0}
            max={reste(valeur) ?? 1000}
            placeholder="0"
            valeur={nombres[valeur] ?? ''}
            onChange={(n) => onChange({ ...nombres, [valeur]: n })}
            aide={reste(valeur) != null ? `Reste ${reste(valeur)}` : undefined}
          />
        ))}
      </div>
      {onNumeros && (
        <>
          <label className="case">
            <input
              type="checkbox"
              checked={choisir}
              onChange={(e) => {
                setChoisir(e.target.checked)
                if (!e.target.checked) onNumeros({})
              }}
            />
            Choisir les numéros de série (sinon SIGA prend les suivants)
          </label>
          {choisir &&
            VALEURS_BONS.filter((valeur) => Number(nombres[valeur]) > 0).map((valeur) => (
              <Champ
                key={valeur}
                libelle={`Numéros des bons de ${htg(valeur)}`}
                placeholder="001201 à 001205, 001210"
                valeur={numeros?.[valeur] ?? ''}
                onChange={(n) => onNumeros({ ...numeros, [valeur]: n })}
              />
            ))}
        </>
      )}
      <p role="status">
        Total : <strong>{htg(montantBons(enCoupures(nombres)))}</strong>
      </p>
    </fieldset>
  )
}
