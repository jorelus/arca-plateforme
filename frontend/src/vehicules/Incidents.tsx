import { useState } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Choix, Texte } from './Champs.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { htg, nombre, texte } from './formats.ts'
import {
  LIBELLES_ASSURANCE,
  LIBELLES_INCIDENT,
  LIBELLES_STATUT_ENTRETIEN,
  type AssuranceIncident,
  type Incident,
  type LigneVehicule,
  type TypeIncident,
} from './types.ts'

interface Suite {
  onFermer: () => void
  onFait: () => void
}
interface VehiculeChoisi {
  id: number
  libelle: string
}

const envoyerPhotos = async (id: number, photos: File[], envoyees: Set<File>) => {
  for (const p of photos) {
    if (envoyees.has(p)) continue
    await api.televerser(`/api/vehicules/incidents/${id}/photos`, p)
    envoyees.add(p)
  }
}

function ChoixPhotos({ onChange }: { onChange: (f: File[]) => void }) {
  return (
    <label className="pleine-largeur">
      <span>Photos des dégâts, constat</span>
      <input type="file" multiple accept="image/jpeg,image/png,application/pdf" onChange={(e) => onChange([...(e.target.files ?? [])])} />
      <span className="aide">JPEG, PNG ou PDF, 10 Mo au plus par fichier.</span>
    </label>
  )
}

/** Déclaration d'un accident ou d'une panne, par celui qui conduit ou par la logistique, qui peut aussi la corriger. */
export function DialogueIncident({
  vehicules,
  incident: i,
  gerer = false,
  onFermer,
  onFait,
}: { vehicules: VehiculeChoisi[]; incident?: Incident; gerer?: boolean } & Suite) {
  const [vehiculeId, setVehiculeId] = useState(vehicules.length === 1 ? String(vehicules[0].id) : '')
  const [type, setType] = useState<TypeIncident | ''>(i?.type ?? '')
  const [date, setDate] = useState(i?.date ?? aujourdhuiIso())
  const [lieu, setLieu] = useState(i?.lieu ?? '')
  const [conducteurId, setConducteurId] = useState<number | null>(i?.conducteurId ?? null)
  const [conducteurNom, setConducteurNom] = useState(i?.conducteurNom ?? '')
  const [circonstances, setCirconstances] = useState(i?.circonstances ?? '')
  const [degats, setDegats] = useState(i?.degats ?? '')
  const [tiers, setTiers] = useState(i?.tiers ?? '')
  const [immobilise, setImmobilise] = useState(false)
  const [photos, setPhotos] = useState<File[]>([])
  // Si une photo ne passe pas, un nouvel envoi reprend le dossier déjà créé au lieu d'en faire un second.
  const [cree, setCree] = useState<{ id: number; envoyees: Set<File> } | null>(null)
  const accident = type === 'ACCIDENT'
  const fermer = cree ? onFait : onFermer
  return (
    <FormulaireDialogue
      titre={i ? 'Modifier le dossier' : 'Déclarer un accident ou une panne'}
      libelleEnvoi={i ? 'Enregistrer' : cree ? 'Envoyer les photos' : 'Déclarer'}
      icone="alerte"
      teinte="brique"
      intro={[vehicules.length === 1 && `${vehicules[0].libelle}.`, !i && !gerer && 'La logistique est prévenue tout de suite.'].filter(Boolean).join(' ')}
      onFermer={fermer}
      envoyer={async () => {
        const corps = {
          type,
          date,
          lieu: texte(lieu),
          conducteurId,
          conducteurNom: texte(conducteurNom),
          circonstances,
          degats: texte(degats),
          tiers: accident ? texte(tiers) : null,
          immobilise,
          version: i?.version,
        }
        if (i) {
          await api.put(`/api/vehicules/incidents/${i.id}`, corps)
        } else {
          let dossier = cree
          if (!dossier) {
            const { id } = await api.post<Incident>(`/api/vehicules/parc/${vehiculeId}/incidents`, corps)
            dossier = { id, envoyees: new Set() }
            if (photos.length > 0) setCree(dossier)
          }
          await envoyerPhotos(dossier.id, photos, dossier.envoyees)
        }
        onFait()
      }}
    >
      {cree ? (
        <>
          <p className="alerte alerte-info">La déclaration est enregistrée. Il reste à envoyer les photos.</p>
          <ChoixPhotos onChange={setPhotos} />
        </>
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
          <Choix libelle="Que s'est-il passé ?" vide="— Choisir —" valeur={type} onChange={setType} libelles={LIBELLES_INCIDENT} />
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
          <Champ libelle="Lieu" maxLength={200} valeur={lieu} onChange={setLieu} />
          {gerer && !conducteurNom && <ChoixAgent libelle="Chauffeur" valeur={conducteurId} onChange={setConducteurId} requis={false} />}
          {i?.conducteurId != null && conducteurId === i.conducteurId && <p className="aide">Chauffeur enregistré : {i.conducteur}</p>}
          <Champ
            libelle={gerer ? "Nom du chauffeur, s'il n'est pas dans la liste" : 'Nom du chauffeur, si ce n’est pas vous'}
            maxLength={150}
            valeur={conducteurNom}
            onChange={setConducteurNom}
          />
          <Texte libelle="Explication" requis max={2000} valeur={circonstances} onChange={setCirconstances} />
          <Texte libelle="Dégâts" requis={accident} max={2000} valeur={degats} onChange={setDegats} />
          {accident && <Texte libelle="Autre véhicule ou personne (plaque, nom, téléphone, assurance)" valeur={tiers} onChange={setTiers} />}
          {!i && (
            <>
              <label className="case">
                <input type="checkbox" checked={immobilise} onChange={(e) => setImmobilise(e.target.checked)} />
                Le véhicule ne peut plus rouler
              </label>
              <ChoixPhotos onChange={setPhotos} />
            </>
          )}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Assurance et frais, tenus par la logistique. */
function DialogueSuivi({ incident: i, onFermer, onFait }: { incident: Incident } & Suite) {
  const [assurance, setAssurance] = useState<AssuranceIncident>(i.assurance ?? 'A_DECLARER')
  const [declareeLe, setDeclareeLe] = useState(i.declareeLe ?? aujourdhuiIso())
  const [reference, setReference] = useState(i.referenceAssurance ?? '')
  const [indemnite, setIndemnite] = useState(i.indemnite?.toString() ?? '')
  const [cout, setCout] = useState(i.cout?.toString() ?? '')
  const accident = i.type === 'ACCIDENT'
  const declaree = accident && assurance === 'DECLAREE'
  return (
    <FormulaireDialogue
      titre={accident ? 'Assurance et frais' : 'Frais'}
      icone="bouclier"
      teinte="bleu"
      intro="Le coût de la réparation se note à la sortie du garage : ne le reportez pas ici."
      onFermer={onFermer}
      envoyer={async () => {
        await api.put(`/api/vehicules/incidents/${i.id}/suivi`, {
          assurance: accident ? assurance : null,
          declareeLe: declaree ? declareeLe : null,
          referenceAssurance: declaree ? texte(reference) : null,
          indemnite: declaree ? nombre(indemnite) : null,
          cout: nombre(cout),
          version: i.version,
        })
        onFait()
      }}
    >
      {accident && <Choix libelle="Déclaration à l'assurance" valeur={assurance} onChange={setAssurance} libelles={LIBELLES_ASSURANCE} />}
      {declaree && (
        <>
          <Champ libelle="Déclarée le" type="date" required min={i.date} max={aujourdhuiIso()} valeur={declareeLe} onChange={setDeclareeLe} />
          <Champ libelle="Numéro de dossier" maxLength={100} valeur={reference} onChange={setReference} />
          <Champ libelle="Somme remboursée, en gourdes" inputMode="decimal" valeur={indemnite} onChange={setIndemnite} />
        </>
      )}
      <Champ libelle="Autres frais, en gourdes" aide="Remorquage, constat, etc." inputMode="decimal" valeur={cout} onChange={setCout} />
    </FormulaireDialogue>
  )
}

function DialogueReparation({ incident: i, onFermer, onFait }: { incident: Incident } & Suite) {
  const [enCours, setEnCours] = useState(true)
  const [date, setDate] = useState(aujourdhuiIso())
  const [garage, setGarage] = useState('')
  const [travaux, setTravaux] = useState(i.degats ?? i.circonstances)
  return (
    <FormulaireDialogue
      titre="Envoyer en réparation"
      icone="outil"
      teinte="ambre"
      intro="La réparation s'ajoute aux entretiens du véhicule. Son coût se note à la sortie du garage."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/incidents/${i.id}/reparation`, { date, garage: texte(garage), travaux, enCours })
        onFait()
      }}
    >
      <label className="case">
        <input type="checkbox" checked={enCours} onChange={(e) => setEnCours(e.target.checked)} />
        Le véhicule est déjà au garage
      </label>
      <Champ
        libelle={enCours ? 'Entré au garage le' : 'Prévu le'}
        type="date"
        required
        max={enCours ? aujourdhuiIso() : undefined}
        valeur={date}
        onChange={setDate}
      />
      <Champ libelle="Garage" maxLength={150} valeur={garage} onChange={setGarage} />
      <Texte libelle="Travaux à faire" requis max={2000} valeur={travaux} onChange={setTravaux} />
    </FormulaireDialogue>
  )
}

function DialogueCloture({ incident: i, onFermer, onFait }: { incident: Incident } & Suite) {
  const [suite, setSuite] = useState('')
  return (
    <FormulaireDialogue
      titre="Clore le dossier"
      libelleEnvoi="Clore"
      icone="valide"
      teinte="vert"
      intro={`${LIBELLES_INCIDENT[i.type]} du ${dateFr(i.date)}, ${i.vehicule}. Celui qui l'a déclaré est prévenu.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/incidents/${i.id}/cloture`, { suite })
        onFait()
      }}
    >
      <Texte libelle="Ce qui a été fait" requis max={1000} valeur={suite} onChange={setSuite} />
    </FormulaireDialogue>
  )
}

function Photos({ incident: i, gerer, onFait }: { incident: Incident; gerer: boolean; onFait: () => void }) {
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const agir = async (action: () => Promise<unknown>) => {
    setErreur(null)
    setEnvoi(true)
    try {
      await action()
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnvoi(false)
      onFait()
    }
  }
  return (
    <CarteFiche titre="Photos et constat" icone="document" teinte="violet" libre className="pleine">
      {i.photos.length === 0 && <p className="discret">Aucune photo.</p>}
      <ul className="photos-incident">
        {i.photos.map((p) => {
          const url = `/api/vehicules/incidents/${i.id}/photos/${p.id}`
          return (
            <li key={p.id}>
              <a href={url} target="_blank" rel="noreferrer">
                {p.typeMime === 'application/pdf' ? p.nom : <img src={url} alt={p.nom} loading="lazy" />}
              </a>
              {gerer && (
                <button type="button" className="lien" disabled={envoi} onClick={() => agir(() => api.supprimer(url))}>
                  Retirer
                </button>
              )}
            </li>
          )
        })}
      </ul>
      {!i.closLe && (
        <label>
          <span>Ajouter des photos</span>
          <input
            type="file"
            multiple
            disabled={envoi}
            accept="image/jpeg,image/png,application/pdf"
            onChange={(e) => {
              const fichiers = [...(e.target.files ?? [])]
              e.target.value = ''
              if (fichiers.length > 0) agir(() => envoyerPhotos(i.id, fichiers, new Set()))
            }}
          />
        </label>
      )}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
    </CarteFiche>
  )
}

const PastilleIncident = ({ incident: i }: { incident: Incident }) => (
  <span className={`pastille pastille-${i.closLe ? 'grise' : 'ambre'}`}>{i.closLe ? 'Clos' : 'Ouvert'}</span>
)
const PastilleAssurance = ({ assurance }: { assurance: AssuranceIncident }) => (
  <span className={`pastille pastille-${{ A_DECLARER: 'brique', DECLAREE: 'verte', SANS_OBJET: 'grise' }[assurance]}`}>
    {LIBELLES_ASSURANCE[assurance]}
  </span>
)

type Action = 'modifier' | 'suivi' | 'reparation' | 'cloture' | 'suppression'

/** Tout le dossier : ce qui s'est passé, l'assurance, la réparation, le coût et les photos. */
function Dossier({ incident: i, gerer, onFermer, onChange }: { incident: Incident; gerer: boolean; onFermer: () => void; onChange: () => void }) {
  const [action, setAction] = useState<Action | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const suite = {
    onFermer: () => setAction(null),
    onFait: () => {
      setAction(null)
      onChange()
    },
  }
  if (action === 'modifier') return <DialogueIncident vehicules={[{ id: i.vehiculeId, libelle: i.vehicule }]} incident={i} gerer {...suite} />
  if (action === 'suivi') return <DialogueSuivi incident={i} {...suite} />
  if (action === 'reparation') return <DialogueReparation incident={i} {...suite} />
  if (action === 'cloture') return <DialogueCloture incident={i} {...suite} />
  if (action === 'suppression') {
    return (
      <DialogueConfirmation
        titre="Confirmer la suppression"
        message="Supprimer définitivement ce dossier et ses photos ?"
        bouton="Supprimer"
        url={`/api/vehicules/incidents/${i.id}`}
        suppression
        onFermer={suite.onFermer}
        onFait={() => {
          onFermer()
          onChange()
        }}
      />
    )
  }
  const bouton = (libelle: string, a: Action, classe = 'secondaire') => (
    <button type="button" className={classe} onClick={() => setAction(a)}>
      {libelle}
    </button>
  )
  return (
    <Dialogue titre={`${LIBELLES_INCIDENT[i.type]} du ${dateFr(i.date)}`} grande onFermer={onFermer}>
      <p>
        <strong>{i.vehicule}</strong> <PastilleIncident incident={i} />
      </p>
      {gerer && (
        <div className="barre-actions">
          {i.closLe ? (
            <button
              type="button"
              className="secondaire"
              onClick={async () => {
                setErreur(null)
                try {
                  await api.post(`/api/vehicules/incidents/${i.id}/reouverture`)
                  onChange()
                } catch (ex) {
                  setErreur(messageErreur(ex))
                }
              }}
            >
              Rouvrir
            </button>
          ) : (
            <>
              {bouton(i.type === 'ACCIDENT' ? 'Assurance et frais' : 'Frais', 'suivi')}
              {!i.reparation && bouton('Envoyer en réparation', 'reparation')}
              {i.assurance !== 'A_DECLARER' && bouton('Clore le dossier', 'cloture')}
              {bouton('Modifier', 'modifier')}
              {bouton('Supprimer', 'suppression', 'lien')}
            </>
          )}
        </div>
      )}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
      <div className="grille-cartes">
        <CarteFiche titre="Ce qui s'est passé" icone="alerte" teinte="brique">
          <Ligne libelle="Lieu">{i.lieu}</Ligne>
          <Ligne libelle="Chauffeur">{i.conducteur}</Ligne>
          <Ligne libelle="Explication">{i.circonstances}</Ligne>
          <Ligne libelle="Dégâts">{i.degats}</Ligne>
          {i.type === 'ACCIDENT' && <Ligne libelle="Autre véhicule ou personne">{i.tiers}</Ligne>}
          <Ligne libelle="Déclaré par">{i.auteur}</Ligne>
          {i.closLe && <Ligne libelle="Suite">{`${i.suite} (${dateFr(i.closLe)})`}</Ligne>}
        </CarteFiche>
        {i.assurance && (
          <CarteFiche titre="Assurance" icone="bouclier" teinte="bleu">
            <Ligne libelle="Déclaration">
              <PastilleAssurance assurance={i.assurance} />
            </Ligne>
            {i.assurance === 'DECLAREE' && (
              <>
                <Ligne libelle="Déclarée le">{dateFr(i.declareeLe)}</Ligne>
                <Ligne libelle="Numéro de dossier">{i.referenceAssurance}</Ligne>
                <Ligne libelle="Remboursé">{htg(i.indemnite)}</Ligne>
              </>
            )}
          </CarteFiche>
        )}
        <CarteFiche titre="Réparation et coût" icone="argent" teinte="vert">
          <Ligne libelle="Réparation">
            {i.reparation &&
              [LIBELLES_STATUT_ENTRETIEN[i.reparation.statut], i.reparation.garage, dateFr(i.reparation.dateFin ?? i.reparation.dateDebut)]
                .filter(Boolean)
                .join(', ')}
          </Ligne>
          <Ligne libelle="Coût de la réparation">{htg(i.reparation?.cout)}</Ligne>
          <Ligne libelle="Autres frais">{htg(i.cout)}</Ligne>
          <Ligne libelle="Coût total">{i.coutTotal != null && <strong>{htg(i.coutTotal)}</strong>}</Ligne>
        </CarteFiche>
        <Photos incident={i} gerer={gerer && !i.closLe} onFait={onChange} />
      </div>
    </Dialogue>
  )
}

/** Tableau des dossiers ; chaque ligne ouvre le dossier. */
export function TableauIncidents({
  incidents,
  gerer,
  sansVehicule = false,
  onChange,
}: {
  incidents: Incident[]
  gerer: boolean
  sansVehicule?: boolean
  onChange: () => void
}) {
  const [ouvert, setOuvert] = useState<number | null>(null)
  const dossier = incidents.find((i) => i.id === ouvert)
  return (
    <>
      <table className="tableau">
        <thead>
          <tr>
            <th>Date</th>
            {!sansVehicule && <th>Véhicule</th>}
            <th>Chauffeur</th>
            <th>Dégâts</th>
            <th>Assurance</th>
            <th>Coût</th>
            <th>État</th>
          </tr>
        </thead>
        <tbody>
          {incidents.map((i) => (
            <tr key={i.id}>
              <td>
                <button className="lien" onClick={() => setOuvert(i.id)}>
                  {LIBELLES_INCIDENT[i.type]} du {dateFr(i.date)}
                </button>
                {i.lieu && <div className="discret">{i.lieu}</div>}
              </td>
              {!sansVehicule && <td>{i.vehicule}</td>}
              <td>{i.conducteur}</td>
              <td>
                {i.degats ?? i.circonstances}
                {i.photos.length > 0 && <div className="discret">{i.photos.length === 1 ? '1 photo' : `${i.photos.length} photos`}</div>}
              </td>
              <td>{i.assurance && <PastilleAssurance assurance={i.assurance} />}</td>
              <td>{htg(i.coutTotal)}</td>
              <td>
                <PastilleIncident incident={i} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {dossier && <Dossier incident={dossier} gerer={gerer} onFermer={() => setOuvert(null)} onChange={onChange} />}
    </>
  )
}

/** Onglet de la fiche d'un véhicule. */
export function IncidentsDuVehicule({ vehicule, gerer, onChange }: { vehicule: VehiculeChoisi; gerer: boolean; onChange: () => void }) {
  const { donnees, erreur, recharger } = useDonnees<Incident[]>(`/api/vehicules/incidents?vehiculeId=${vehicule.id}`)
  const [declaration, setDeclaration] = useState(false)
  // L'état du véhicule et ses entretiens changent aussi.
  const change = () => {
    recharger()
    onChange()
  }
  return (
    <>
      <div className="barre-onglet">{gerer && <button onClick={() => setDeclaration(true)}>Déclarer un accident ou une panne</button>}</div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && <p className="discret">Aucun accident ni panne.</p>}
      {!!donnees?.length && <TableauIncidents incidents={donnees} gerer={gerer} sansVehicule onChange={change} />}
      {declaration && (
        <DialogueIncident
          vehicules={[vehicule]}
          gerer
          onFermer={() => setDeclaration(false)}
          onFait={() => {
            setDeclaration(false)
            change()
          }}
        />
      )}
    </>
  )
}

/** Déclaration depuis la liste : tout véhicule du parc encore en usage. */
export function DeclarationParc(suite: Suite) {
  const { donnees, erreur } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const vehicules = donnees?.filter((v) => v.statut !== 'REFORME').map((v) => ({ id: v.id, libelle: `${v.immatriculation} · ${v.libelle}` }))
  if (erreur || vehicules?.length === 0) {
    return (
      <Dialogue titre="Déclarer un accident ou une panne" agrandissable={false} onFermer={suite.onFermer}>
        <p className="alerte alerte-info">{erreur ?? "Enregistrez d'abord un véhicule dans le parc."}</p>
      </Dialogue>
    )
  }
  return vehicules ? <DialogueIncident vehicules={vehicules} gerer {...suite} /> : null
}
