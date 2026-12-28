import { useState } from 'react'
import { api } from '../api/client.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { enFrequences, enSaisieFrequences, type SaisieFrequence } from './frequences.ts'
import { LIBELLES_OPERATION, type FicheVehicule, type Operation } from './types.ts'

/** Une ligne par opération, en kilomètres et en mois ; pour un véhicule, on choisit celles qui lui sont propres. */
export default function ChampsFrequences({
  lignes,
  onChange,
  parVehicule = false,
}: {
  lignes: SaisieFrequence[]
  onChange: (l: SaisieFrequence[]) => void
  parVehicule?: boolean
}) {
  // Change la fréquence d'un seul type d'entretien.
  const changer = (operation: Operation, champ: Partial<SaisieFrequence>) =>
    onChange(lignes.map((l) => (l.operation === operation ? { ...l, ...champ } : l)))
  return (
    <table className="tableau pleine-largeur">
      <thead>
        <tr>
          <th>Entretien</th>
          {parVehicule && <th>Propre à ce véhicule</th>}
          <th>Tous les (km)</th>
          <th>Ou tous les (mois)</th>
        </tr>
      </thead>
      <tbody>
        {lignes.map((l) => {
          const nom = LIBELLES_OPERATION[l.operation]
          const fige = parVehicule && !l.propre
          return (
            <tr key={l.operation}>
              <th scope="row">{nom}</th>
              {parVehicule && (
                <td>
                  <input
                    type="checkbox"
                    aria-label={`${nom} : fréquence propre à ce véhicule`}
                    checked={l.propre}
                    onChange={(e) => changer(l.operation, { propre: e.target.checked })}
                  />
                </td>
              )}
              <td>
                <input
                  type="number"
                  min={1}
                  max={500000}
                  aria-label={`${nom} : tous les (km)`}
                  disabled={fige}
                  value={l.kilometres}
                  onChange={(e) => changer(l.operation, { kilometres: e.target.value })}
                />
              </td>
              <td>
                <input
                  type="number"
                  min={1}
                  max={240}
                  aria-label={`${nom} : tous les (mois)`}
                  disabled={fige}
                  value={l.mois}
                  onChange={(e) => changer(l.operation, { mois: e.target.value })}
                />
              </td>
            </tr>
          )
        })}
      </tbody>
    </table>
  )
}

/** Fréquences propres à un véhicule. */
export function DialogueFrequences({ vehicule: v, onFermer, onFait }: { vehicule: FicheVehicule; onFermer: () => void; onFait: () => void }) {
  const [lignes, setLignes] = useState(() => enSaisieFrequences(v.intervalles ?? []))
  return (
    <FormulaireDialogue
      titre={`Fréquence des entretiens de ${v.immatriculation}`}
      icone="outil"
      teinte="ambre"
      intro="L'entretien est dû à la première échéance atteinte. Sans case cochée, le véhicule suit la fréquence du parc."
      onFermer={onFermer}
      envoyer={async () => {
        await api.put(`/api/vehicules/parc/${v.id}/intervalles`, enFrequences(lignes))
        onFait()
      }}
    >
      <ChampsFrequences lignes={lignes} onChange={setLignes} parVehicule />
    </FormulaireDialogue>
  )
}
