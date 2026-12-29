import { useState } from 'react'
import { api } from '../api/client.ts'
import { useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Texte } from './Champs.tsx'
import { ChampsControle } from './ControleVehicule.tsx'
import { CONTROLE_VIDE, corpsControle, envoyerPhotosRetour, type Controle } from './controles.ts'
import { ChoixFichiers } from './FichiersJoints.tsx'
import { km, nombre, pourChamp, texte } from './formats.ts'

/** Retour de mission : le kilométrage lu au compteur (D-48), l'état du véhicule et un autre problème, s'il y en a un. */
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
  const { donnees: controles } = useDonnees<Controle[]>(`/api/vehicules/demandes/${demandeId}/controles`)
  // Le dernier : si le véhicule a changé avant le départ, le premier contrôle portait sur l'autre.
  const depart = controles?.filter((c) => c.moment === 'DEPART').at(-1)
  const [valeur, setValeur] = useState('')
  const [retour, setRetour] = useState(() => pourChamp(new Date().toISOString()))
  const [controle, setControle] = useState(CONTROLE_VIDE)
  const [probleme, setProbleme] = useState('')
  const [photos, setPhotos] = useState<File[]>([])
  // Le retour ne s'enregistre qu'une fois : si une photo ne passe pas, seules les photos repartent.
  const [envoyees, setEnvoyees] = useState<Set<File> | null>(null)
  return (
    <FormulaireDialogue
      titre="Retour de mission"
      libelleEnvoi={envoyees ? 'Envoyer les photos' : 'Enregistrer le retour'}
      icone="entree"
      teinte="vert"
      intro={`${vehicule} : ${km(kilometrage)} au départ.`}
      onFermer={envoyees ? onFait : onFermer}
      envoyer={async () => {
        let suite = envoyees
        if (!suite) {
          await api.post(`/api/vehicules/demandes/${demandeId}/retour`, {
            kilometrage: nombre(valeur),
            retour: texte(retour),
            probleme: texte(probleme),
            controle: corpsControle(controle),
          })
          suite = new Set()
          if (photos.length > 0) setEnvoyees(suite)
        }
        await envoyerPhotosRetour(demandeId, photos, suite)
        onFait()
      }}
    >
      {envoyees ? (
        <p className="alerte alerte-info">Le retour est enregistré. Il reste à envoyer les photos.</p>
      ) : (
        <>
          <Champ libelle="Kilométrage au retour" type="number" required min={kilometrage} valeur={valeur} onChange={setValeur} />
          <Champ libelle="Retour le" type="datetime-local" required valeur={retour} onChange={setRetour} />
          <ChampsControle valeur={controle} onChange={setControle} depart={depart} />
          <Texte libelle="Autre problème constaté (facultatif)" max={1000} valeur={probleme} onChange={setProbleme} />
        </>
      )}
      <ChoixFichiers libelle="Photos (les quatre côtés, et chaque dégât), 10 au plus" onChange={setPhotos} />
    </FormulaireDialogue>
  )
}
