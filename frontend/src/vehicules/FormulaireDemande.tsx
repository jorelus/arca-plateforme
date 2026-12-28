import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import { NoteRequis, Section } from '../composants/Formulaire.tsx'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { Champ, Texte } from './Champs.tsx'
import { nombre, pourChamp } from './formats.ts'
import type { FicheDemande } from './types.ts'

/** Demander un véhicule pour une mission, ou corriger sa demande avant qu'elle soit examinée. */
export default function FormulaireDemande({
  demande: d,
  auNomDe = false,
  onFermer,
  onEnregistre,
}: {
  demande?: FicheDemande
  /** Le gestionnaire du parc choisit l'entité pour laquelle il demande. */
  auNomDe?: boolean
  onFermer: () => void
  onEnregistre: (d: FicheDemande) => void
}) {
  const { etat } = useAuth()
  const choixEntite = auNomDe && !d
  const { donnees: entites } = useDonnees<EntiteVue[]>(choixEntite ? '/api/organigramme' : null)
  // Son propre service au départ : il demande alors pour lui-même.
  const [directionId, setDirectionId] = useState(d?.directionId ?? (auNomDe ? (etat.utilisateur?.directionId ?? null) : null))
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
      intro={`${choixEntite ? "Le directeur de l'entité choisie" : 'Votre directeur'} valide la demande, puis le directeur administratif. La logistique attribue ensuite un véhicule libre.`}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          directionId,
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
        {choixEntite && (
          <ChoixEntite
            libelle="Pour quelle direction ou quel service ?"
            // Le Conseil d'administration ne demande pas de véhicule (D-55).
            entites={(entites ?? []).filter((e) => e.type !== 'CONSEIL_ADMINISTRATION')}
            valeur={directionId}
            onChange={setDirectionId}
          />
        )}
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
