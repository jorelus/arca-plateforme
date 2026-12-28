import { useState } from 'react'
import { api } from '../api/client.ts'
import { NoteRequis, Section } from '../composants/Formulaire.tsx'
import { aujourdhuiIso } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Choix, Texte } from './Champs.tsx'
import { nombre, texte } from './formats.ts'
import { LIBELLES_CARBURANT, LIBELLES_TYPE, type Carburant, type FicheVehicule, type TypeVehicule } from './types.ts'

/** Valeur en texte pour un champ ; vide si elle manque. */
const s = (v: string | number | null | undefined) => (v == null ? '' : String(v))

/** Enregistrer un véhicule ou modifier sa fiche (VEH-01). */
export default function FormulaireVehicule({
  vehicule: v,
  onFermer,
  onEnregistre,
}: {
  vehicule?: FicheVehicule
  onFermer: () => void
  onEnregistre: (v: FicheVehicule) => void
}) {
  const [f, setF] = useState({
    immatriculation: s(v?.immatriculation),
    type: (v?.type ?? '') as TypeVehicule | '',
    marque: s(v?.marque),
    modele: s(v?.modele),
    annee: s(v?.annee),
    couleur: s(v?.couleur),
    numeroChassis: s(v?.numeroChassis),
    numeroMoteur: s(v?.numeroMoteur),
    carburant: (v?.carburant ?? '') as Carburant | '',
    places: s(v?.places),
    kilometrage: s(v?.kilometrage),
    dateAcquisition: s(v?.dateAcquisition),
    fournisseur: s(v?.fournisseur),
    valeurAcquisition: s(v?.valeurAcquisition),
    observations: s(v?.observations),
  })
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  return (
    <FormulaireDialogue
      titre={v ? `Modifier ${v.immatriculation}` : 'Nouveau véhicule'}
      icone="vehicule"
      teinte="sarcelle"
      intro={v ? 'Le kilométrage se met à jour par un relevé, pas ici.' : 'Le véhicule entre au parc, prêt à être attribué ou affecté.'}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          immatriculation: f.immatriculation,
          type: f.type,
          marque: f.marque,
          modele: f.modele,
          annee: nombre(f.annee),
          couleur: texte(f.couleur),
          numeroChassis: texte(f.numeroChassis),
          numeroMoteur: texte(f.numeroMoteur),
          carburant: f.carburant,
          places: nombre(f.places),
          kilometrage: nombre(f.kilometrage),
          dateAcquisition: texte(f.dateAcquisition),
          fournisseur: texte(f.fournisseur),
          valeurAcquisition: nombre(f.valeurAcquisition),
          observations: texte(f.observations),
          version: v?.version,
        }
        onEnregistre(
          v
            ? await api.put<FicheVehicule>(`/api/vehicules/parc/${v.id}`, corps)
            : await api.post<FicheVehicule>('/api/vehicules/parc', corps),
        )
      }}
    >
      <NoteRequis />
      <Section titre="Identification" icone="etiquette" teinte="bleu">
        <Champ libelle="Plaque d'immatriculation" required maxLength={20} {...champ('immatriculation')} />
        <Choix libelle="Type" vide="— Choisir —" libelles={LIBELLES_TYPE} valeur={f.type} onChange={(type) => setF({ ...f, type })} />
        <Champ libelle="Marque" required maxLength={100} {...champ('marque')} />
        <Champ libelle="Modèle" required maxLength={100} {...champ('modele')} />
        <Champ libelle="Année" type="number" min={1950} max={Number(aujourdhuiIso().slice(0, 4))} {...champ('annee')} />
        <Champ libelle="Couleur" maxLength={50} {...champ('couleur')} />
        <Champ libelle="Numéro de châssis" maxLength={50} {...champ('numeroChassis')} />
        <Champ libelle="Numéro de moteur" maxLength={50} {...champ('numeroMoteur')} />
      </Section>
      <Section titre="Utilisation" icone="vehicule" teinte="sarcelle">
        <Choix
          libelle="Carburant"
          vide="— Choisir —"
          libelles={LIBELLES_CARBURANT}
          valeur={f.carburant}
          onChange={(carburant) => setF({ ...f, carburant })}
        />
        <Champ libelle="Places, chauffeur compris" type="number" min={1} max={100} {...champ('places')} />
        {!v && <Champ libelle="Kilométrage au compteur" type="number" min={0} required {...champ('kilometrage')} />}
      </Section>
      <Section titre="Acquisition" icone="argent" teinte="vert">
        <Champ libelle="Date d'acquisition" type="date" max={aujourdhuiIso()} {...champ('dateAcquisition')} />
        <Champ libelle="Fournisseur" maxLength={150} {...champ('fournisseur')} />
        <Champ libelle="Valeur (HTG)" type="number" min={0} step="0.01" {...champ('valeurAcquisition')} />
        <Texte libelle="Observations" {...champ('observations')} />
      </Section>
    </FormulaireDialogue>
  )
}
