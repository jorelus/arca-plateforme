import { useState } from 'react'
import { api } from '../api/client.ts'
import { dateFr } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Choix, Texte } from './Champs.tsx'
import { LIBELLES_SIGNALEMENT, type Signalement, type TypeSignalement } from './types.ts'

interface Suite {
  onFermer: () => void
  onFait: () => void
}

/** Bruit, voyant, fuite : la logistique est prévenue et le véhicule passe dans la liste à entretenir. */
export function DialogueSignalement({ vehicules, onFermer, onFait }: { vehicules: { id: number; libelle: string }[] } & Suite) {
  const [vehiculeId, setVehiculeId] = useState(vehicules.length === 1 ? String(vehicules[0].id) : '')
  const [type, setType] = useState<TypeSignalement | ''>('')
  const [description, setDescription] = useState('')
  return (
    <FormulaireDialogue
      titre="Signaler un problème"
      libelleEnvoi="Prévenir la logistique"
      icone="alerte"
      teinte="brique"
      intro={vehicules.length === 1 ? `${vehicules[0].libelle}. La logistique est prévenue tout de suite.` : 'La logistique est prévenue tout de suite.'}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/parc/${vehiculeId}/signalements`, { type, description })
        onFait()
      }}
    >
      {vehicules.length > 1 && (
        <Choix
          libelle="Véhicule"
          vide="— Choisir —"
          valeur={vehiculeId}
          onChange={setVehiculeId}
          libelles={Object.fromEntries(vehicules.map((v) => [String(v.id), v.libelle]))}
        />
      )}
      <Choix libelle="Problème" vide="— Choisir —" valeur={type} onChange={setType} libelles={LIBELLES_SIGNALEMENT} />
      <Texte libelle="Ce que vous avez remarqué" requis max={1000} valeur={description} onChange={setDescription} />
    </FormulaireDialogue>
  )
}

/** Note ce qui a été fait pour un problème signalé. */
export function DialogueTraitement({ signalement: s, onFermer, onFait }: { signalement: Signalement } & Suite) {
  const [suite, setSuite] = useState('')
  return (
    <FormulaireDialogue
      titre="Problème traité"
      icone="valide"
      teinte="vert"
      intro={`${LIBELLES_SIGNALEMENT[s.type]}, signalé le ${dateFr(s.date)} : ${s.description}`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/signalements/${s.id}/traitement`, { suite })
        onFait()
      }}
    >
      <Texte libelle="Ce qui a été fait" requis valeur={suite} onChange={setSuite} />
    </FormulaireDialogue>
  )
}
