import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client.ts'
import { aujourdhuiIso } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Choix, Texte } from './Champs.tsx'
import { envoyerFichiers } from './envoiFichiers.ts'
import { ChoixFichiers } from './FichiersJoints.tsx'
import { km, nombre, texte } from './formats.ts'
import { LIBELLES_POSITION, LIBELLES_REMPLACEMENT, type FicheReparation, type PositionPneu, type TypeRemplacement } from './types.ts'

interface Suite {
  onFermer: () => void
  onFait: () => void
}

/** Adresse de la demande sur le serveur. */
const adresse = (id: number) => `/api/vehicules/reparations/${id}`

/** Demande faite par celui qui utilise le véhicule ou par la logistique ; elle s'ouvre une fois envoyée. */
export function DialogueDemandeReparation({
  vehicules,
  incidentId,
  signalementId,
  probleme: propose = '',
  onFermer,
}: {
  vehicules: { id: number; libelle: string }[]
  incidentId?: number
  signalementId?: number
  probleme?: string
  onFermer: () => void
}) {
  const aller = useNavigate()
  const [vehiculeId, setVehiculeId] = useState(vehicules.length === 1 ? String(vehicules[0].id) : '')
  const [probleme, setProbleme] = useState(propose)
  const [immobilise, setImmobilise] = useState(false)
  const [photos, setPhotos] = useState<File[]>([])
  // Si une photo ne passe pas, un nouvel envoi reprend la demande déjà créée.
  const [cree, setCree] = useState<{ id: number; envoyees: Set<File> } | null>(null)
  // Ouvre la fiche de la demande.
  const ouvrir = (id: number) => aller(`/vehicules/reparations/${id}`)
  return (
    <FormulaireDialogue
      titre="Demander une réparation"
      libelleEnvoi={cree ? 'Envoyer les photos' : 'Envoyer la demande'}
      icone="outil"
      teinte="ambre"
      intro={`${vehicules.length === 1 ? `${vehicules[0].libelle}. ` : ''}La logistique examine la demande et choisit le garage.`}
      onFermer={cree ? () => ouvrir(cree.id) : onFermer}
      envoyer={async () => {
        let demande = cree
        if (!demande) {
          const { id } = await api.post<FicheReparation>(`/api/vehicules/parc/${vehiculeId}/reparations`, {
            probleme,
            immobilise,
            incidentId,
            signalementId,
          })
          demande = { id, envoyees: new Set() }
          if (photos.length > 0) setCree(demande)
        }
        await envoyerFichiers(`${adresse(demande.id)}/fichiers?categorie=PHOTO`, photos, demande.envoyees)
        ouvrir(demande.id)
      }}
    >
      {cree ? (
        <p className="alerte alerte-info">La demande est enregistrée. Il reste à envoyer les photos.</p>
      ) : (
        <>
          {vehicules.length > 1 && (
            <Choix
              libelle="Véhicule"
              vide="— Choisir —"
              valeur={vehiculeId}
              onChange={setVehiculeId}
              libelles={Object.fromEntries(vehicules.map((v) => [String(v.id), v.libelle]))}
            />
          )}
          <Texte libelle="Problème à réparer" requis max={2000} valeur={probleme} onChange={setProbleme} />
          <Immobilise valeur={immobilise} onChange={setImmobilise} />
        </>
      )}
      <ChoixFichiers libelle="Photos du problème" onChange={setPhotos} />
    </FormulaireDialogue>
  )
}

/** Case « Le véhicule ne peut plus rouler ». */
const Immobilise = ({ valeur, onChange }: { valeur: boolean; onChange: (v: boolean) => void }) => (
  <label className="case">
    <input type="checkbox" checked={valeur} onChange={(e) => onChange(e.target.checked)} />
    Le véhicule ne peut plus rouler
  </label>
)

/** Correction de la demande par le demandeur. */
export function DialogueModification({ reparation: r, onFermer, onFait }: { reparation: FicheReparation } & Suite) {
  const [probleme, setProbleme] = useState(r.probleme)
  const [immobilise, setImmobilise] = useState(r.immobilise)
  return (
    <FormulaireDialogue
      titre="Modifier la demande"
      icone="outil"
      teinte="ambre"
      intro={r.vehicule}
      onFermer={onFermer}
      envoyer={async () => {
        await api.put(adresse(r.id), { probleme, immobilise, version: r.version })
        onFait()
      }}
    >
      <Texte libelle="Problème à réparer" requis max={2000} valeur={probleme} onChange={setProbleme} />
      <Immobilise valeur={immobilise} onChange={setImmobilise} />
    </FormulaireDialogue>
  )
}

/** Avis de la logistique : garage, travaux et devis. */
export function DialogueDevis({ reparation: r, onFermer, onFait }: { reparation: FicheReparation } & Suite) {
  const [garage, setGarage] = useState(r.garage ?? '')
  const [travaux, setTravaux] = useState(r.travaux ?? r.probleme)
  const [devis, setDevis] = useState(r.devis?.toString() ?? '')
  const [scans, setScans] = useState<File[]>([])
  const [envoyes] = useState(() => new Set<File>())
  return (
    <FormulaireDialogue
      titre={r.devis == null ? 'Enregistrer le devis' : 'Modifier le devis'}
      icone="argent"
      teinte="bleu"
      intro="Selon le montant, la réparation est accordée tout de suite ou part en validation."
      onFermer={onFermer}
      envoyer={async () => {
        // Le scan d'abord : le devis enregistré, la demande peut déjà être en décision.
        await envoyerFichiers(`${adresse(r.id)}/fichiers?categorie=DEVIS`, scans, envoyes)
        await api.put(`${adresse(r.id)}/devis`, { garage, travaux, devis: nombre(devis), version: r.version })
        onFait()
      }}
    >
      <Champ libelle="Garage" required maxLength={150} valeur={garage} onChange={setGarage} />
      <Champ libelle="Montant du devis, en gourdes" required inputMode="decimal" valeur={devis} onChange={setDevis} />
      <Texte libelle="Travaux à faire" requis max={2000} valeur={travaux} onChange={setTravaux} />
      <ChoixFichiers libelle="Devis du garage, scan ou photo" onChange={setScans} />
    </FormulaireDialogue>
  )
}

/** Entrée du véhicule au garage. */
export function DialogueGarage({ reparation: r, onFermer, onFait }: { reparation: FicheReparation } & Suite) {
  const [sortie, setSortie] = useState('')
  return (
    <FormulaireDialogue
      titre="Entrée au garage"
      libelleEnvoi="Le véhicule est au garage"
      icone="outil"
      teinte="ambre"
      intro={`${r.vehicule} entre aujourd'hui chez ${r.garage}. Il ne sera plus proposé pour une mission.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`${adresse(r.id)}/garage`, { sortiePrevue: texte(sortie) })
        onFait()
      }}
    >
      <Champ libelle="Sortie prévue le" type="date" min={aujourdhuiIso()} valeur={sortie} onChange={setSortie} />
    </FormulaireDialogue>
  )
}

interface Piece {
  cle: number
  type: TypeRemplacement
  position: PositionPneu
  designation: string
  quantite: string
}

/** Retour du garage : travaux faits, pièces changées, coût réel et facture. */
export function DialogueRetourGarage({ reparation: r, onFermer, onFait }: { reparation: FicheReparation } & Suite) {
  const [f, setF] = useState({
    dateFin: aujourdhuiIso(),
    kilometrage: '',
    travaux: r.travaux ?? '',
    cout: '',
    prochainKilometrage: '',
    prochaineDate: '',
  })
  const [pieces, setPieces] = useState<Piece[]>([])
  const [factures, setFactures] = useState<File[]>([])
  const [envoyees] = useState(() => new Set<File>())
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  // Change une ligne de la liste des pièces.
  const changer = (cle: number, valeurs: Partial<Piece>) => setPieces(pieces.map((p) => (p.cle === cle ? { ...p, ...valeurs } : p)))
  return (
    <FormulaireDialogue
      titre="Retour du garage"
      libelleEnvoi="Terminer la réparation"
      icone="valide"
      teinte="vert"
      intro={`${r.vehicule} revient de chez ${r.garage}. Le coût s'ajoute au coût total du véhicule.`}
      onFermer={onFermer}
      envoyer={async () => {
        await envoyerFichiers(`${adresse(r.id)}/fichiers?categorie=FACTURE`, factures, envoyees)
        await api.post(`${adresse(r.id)}/retour`, {
          dateFin: f.dateFin,
          kilometrage: nombre(f.kilometrage),
          travaux: f.travaux,
          cout: nombre(f.cout),
          prochainKilometrage: nombre(f.prochainKilometrage),
          prochaineDate: texte(f.prochaineDate),
          pieces: pieces.map((p) => ({
            type: p.type,
            position: p.type === 'PNEU' ? p.position : null,
            designation: texte(p.designation),
            quantite: p.type === 'PNEU' ? 1 : nombre(p.quantite),
          })),
        })
        onFait()
      }}
    >
      <Champ libelle="Sorti le" type="date" required min={r.auGarage?.entree} max={aujourdhuiIso()} {...champ('dateFin')} />
      <Champ
        libelle="Kilométrage au compteur"
        type="number"
        required
        min={r.kilometrage}
        aide={`Dernier connu : ${km(r.kilometrage)}`}
        {...champ('kilometrage')}
      />
      <Champ libelle="Coût réel, en gourdes" aide="Total de la facture, pièces comprises." required inputMode="decimal" {...champ('cout')} />
      <Texte libelle="Travaux faits" requis max={2000} {...champ('travaux')} />
      <fieldset className="pleine-largeur">
        <legend>Pièces changées</legend>
        {pieces.map((p) => (
          <div key={p.cle} className="filtres">
            <Choix libelle="Pièce" valeur={p.type} onChange={(type) => changer(p.cle, { type })} libelles={LIBELLES_REMPLACEMENT} />
            {p.type === 'PNEU' ? (
              <Choix libelle="Position" valeur={p.position} onChange={(position) => changer(p.cle, { position })} libelles={LIBELLES_POSITION} />
            ) : (
              <>
                {p.type !== 'BATTERIE' && (
                  <Champ
                    libelle={p.type === 'AUTRE' ? 'Nom de la pièce' : 'Précision'}
                    required={p.type === 'AUTRE'}
                    maxLength={100}
                    valeur={p.designation}
                    onChange={(designation) => changer(p.cle, { designation })}
                  />
                )}
                <Champ libelle="Quantité" type="number" required min={1} max={100} valeur={p.quantite} onChange={(quantite) => changer(p.cle, { quantite })} />
              </>
            )}
            <button type="button" className="lien" onClick={() => setPieces(pieces.filter((x) => x.cle !== p.cle))}>
              Retirer
            </button>
          </div>
        ))}
        <button
          type="button"
          className="secondaire"
          onClick={() =>
            setPieces([
              ...pieces,
              { cle: (pieces.at(-1)?.cle ?? 0) + 1, type: 'BATTERIE', position: 'AVANT_GAUCHE', designation: '', quantite: '1' },
            ])
          }
        >
          Ajouter une pièce
        </button>
      </fieldset>
      <Champ libelle="Prochain entretien à (km)" type="number" min={0} {...champ('prochainKilometrage')} />
      <Champ libelle="Ou avant le" type="date" min={f.dateFin} {...champ('prochaineDate')} />
      <ChoixFichiers libelle="Facture, scan ou photo" onChange={setFactures} />
    </FormulaireDialogue>
  )
}
