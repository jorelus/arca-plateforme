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
}: {
  legende: string
  nombres: Record<string, string>
  onChange: (nombres: Record<string, string>) => void
  /** Bons disponibles par valeur : on ne peut pas en donner plus. */
  solde?: Record<string, number>
}) {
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
            max={solde ? (solde[valeur] ?? 0) : 1000}
            placeholder="0"
            valeur={nombres[valeur] ?? ''}
            onChange={(n) => onChange({ ...nombres, [valeur]: n })}
            aide={solde ? `Reste ${solde[valeur] ?? 0}` : undefined}
          />
        ))}
      </div>
      <p role="status">
        Total : <strong>{htg(montantBons(enCoupures(nombres)))}</strong>
      </p>
    </fieldset>
  )
}
