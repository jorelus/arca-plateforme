import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ } from './Champs.tsx'
import { htg, nombre, texte } from './formats.ts'
import type { Bon } from './types.ts'

/** Le chauffeur revient de la station : gallons et kilométrage sont obligatoires. */
export default function DialogueRetourBon({ bon: b, onFermer, onFait }: { bon: Bon; onFermer: () => void; onFait: () => void }) {
  const [date, setDate] = useState(b.date)
  const [kilometrage, setKilometrage] = useState(b.kilometrage != null ? String(b.kilometrage) : '')
  const [gallons, setGallons] = useState(b.gallons != null ? String(b.gallons) : '')
  const [station, setStation] = useState(b.station ?? '')
  return (
    <FormulaireDialogue
      titre={`Retour du bon ${b.numero}`}
      libelleEnvoi="Enregistrer le retour"
      icone="carburant"
      teinte="vert"
      intro={`${b.beneficiaire}, ${htg(b.montant)} remis le ${dateFr(b.date)}. Le kilométrage sert à savoir quand faire l'entretien.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/bons/${b.id}/retour`, {
          date,
          kilometrage: nombre(kilometrage),
          gallons: nombre(gallons),
          station: texte(station),
          version: b.version,
        })
        onFait()
      }}
    >
      <Champ libelle="Date du plein" type="date" required min={b.date} max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      <Champ libelle="Gallons reçus" type="number" required min={0.01} step="0.01" valeur={gallons} onChange={setGallons} />
      <Champ libelle="Kilométrage au compteur" type="number" required min={0} valeur={kilometrage} onChange={setKilometrage} />
      <Champ libelle="Station" maxLength={150} valeur={station} onChange={setStation} />
    </FormulaireDialogue>
  )
}
