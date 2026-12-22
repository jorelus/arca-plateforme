import { useState } from 'react'
import { api } from '../api/client.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Texte } from './Champs.tsx'
import { km, nombre, pourChamp, texte } from './formats.ts'

/** Retour de mission : le kilométrage lu au compteur (D-48) et le problème constaté, s'il y en a un. */
export default function DialogueRetour({
  demandeId,
  vehicule,
  kilometrage,
  onFermer,
  onFait,
}: {
  demandeId: number
  vehicule: string
  kilometrage: number
  onFermer: () => void
  onFait: () => void
}) {
  const [valeur, setValeur] = useState('')
  const [retour, setRetour] = useState(() => pourChamp(new Date().toISOString()))
  const [probleme, setProbleme] = useState('')
  return (
    <FormulaireDialogue
      titre="Retour de mission"
      libelleEnvoi="Enregistrer le retour"
      icone="entree"
      teinte="vert"
      intro={`${vehicule} : ${km(kilometrage)} au départ.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/demandes/${demandeId}/retour`, {
          kilometrage: nombre(valeur),
          retour: texte(retour),
          probleme: texte(probleme),
        })
        onFait()
      }}
    >
      <Champ libelle="Kilométrage au retour" type="number" required min={kilometrage} valeur={valeur} onChange={setValeur} />
      <Champ libelle="Retour le" type="datetime-local" required valeur={retour} onChange={setRetour} />
      <Texte libelle="Problème constaté (facultatif)" max={1000} valeur={probleme} onChange={setProbleme} />
    </FormulaireDialogue>
  )
}
