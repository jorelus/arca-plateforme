import { useState } from 'react'
import { api } from '../api/client.ts'
import { NoteRequis, Section } from '../composants/Formulaire.tsx'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Texte } from './Champs.tsx'
import { nombre, pourChamp } from './formats.ts'
import type { FicheDemande } from './types.ts'

/** Demander un véhicule pour une mission, ou corriger sa demande avant qu'elle soit examinée. */
export default function FormulaireDemande({
  demande: d,
  onFermer,
  onEnregistre,
}: {
  demande?: FicheDemande
  onFermer: () => void
  onEnregistre: (d: FicheDemande) => void
}) {
  const [destination, setDestination] = useState(d?.demande.destination ?? '')
  const [motif, setMotif] = useState(d?.motif ?? '')
  const [depart, setDepart] = useState(pourChamp(d?.demande.depart))
  const [retour, setRetour] = useState(pourChamp(d?.demande.retour))
  const [passagers, setPassagers] = useState(String(d?.demande.passagers ?? 1))
  const [avecChauffeur, setAvecChauffeur] = useState(d?.avecChauffeur ?? true)
  return (
    <FormulaireDialogue
      titre={d ? 'Modifier la demande' : 'Demander un véhicule'}
      libelleEnvoi={d ? 'Enregistrer' : 'Envoyer la demande'}
      icone="vehicule"
      teinte="sarcelle"
      intro="Votre directeur valide la demande, puis le directeur administratif. La logistique attribue ensuite un véhicule libre."
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          directionId: d?.directionId ?? null,
          destination,
          motif,
          depart,
          retour,
          passagers: nombre(passagers),
          avecChauffeur,
          version: d?.version,
        }
        onEnregistre(
          d
            ? await api.put<FicheDemande>(`/api/vehicules/demandes/${d.demande.id}`, corps)
            : await api.post<FicheDemande>('/api/vehicules/demandes', corps),
        )
      }}
    >
      <NoteRequis />
      <Section titre="Mission" icone="lieu" teinte="violet">
        <Champ libelle="Destination" required maxLength={200} valeur={destination} onChange={setDestination} />
        <Champ
          libelle="Nombre de passagers"
          type="number"
          required
          min={1}
          max={100}
          valeur={passagers}
          onChange={setPassagers}
        />
        <Texte libelle="Motif de la mission" requis valeur={motif} onChange={setMotif} />
      </Section>
      <Section titre="Dates et chauffeur" icone="calendrier" teinte="bleu">
        <Champ libelle="Départ" type="datetime-local" required valeur={depart} onChange={setDepart} />
        <Champ libelle="Retour prévu" type="datetime-local" required min={depart || undefined} valeur={retour} onChange={setRetour} />
        <label className="case">
          <input type="checkbox" checked={avecChauffeur} onChange={(e) => setAvecChauffeur(e.target.checked)} />
          Avec un chauffeur de l'ARCA
        </label>
      </Section>
    </FormulaireDialogue>
  )
}
