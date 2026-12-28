import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import { envoyerFichiers } from './envoiFichiers.ts'
import { ChoixFichiers } from './FichiersJoints.tsx'
import { km, nombre, texte } from './formats.ts'
import { useFacture } from './useFacture.tsx'
import {
  LIBELLES_DOCUMENT,
  LIBELLES_ENTRETIEN,
  LIBELLES_POSITION,
  LIBELLES_REMPLACEMENT,
  type DocumentVehicule,
  type Entretien,
  type FicheVehicule,
  type PositionPneu,
  type Remplacement,
  type TypeDocument,
  type TypeEntretien,
  type TypeRemplacement,
} from './types.ts'

const s = (v: string | number | null | undefined) => (v == null ? '' : String(v))
interface Suite {
  onFermer: () => void
  onFait: () => void
}

/** Affectation durable à un agent, une direction ou un service (VEH-02). */
export function DialogueAffectation({ vehicule: v, onFermer, onFait }: { vehicule: FicheVehicule } & Suite) {
  const [type, setType] = useState<'AGENT' | 'DIRECTION'>('AGENT')
  const [agentId, setAgentId] = useState<number | null>(null)
  const [directionId, setDirectionId] = useState<number | null>(null)
  const [dateDebut, setDateDebut] = useState(aujourdhuiIso())
  const [observations, setObservations] = useState('')
  const { donnees: entites } = useDonnees<EntiteVue[]>(type === 'DIRECTION' ? '/api/organigramme' : null)
  return (
    <FormulaireDialogue
      titre={`Affecter ${v.immatriculation}`}
      icone="personne"
      intro="Une affectation dure jusqu'à la restitution : le véhicule n'est plus proposé pour les missions."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/parc/${v.id}/affectation`, {
          type,
          agentId: type === 'AGENT' ? agentId : null,
          directionId: type === 'DIRECTION' ? directionId : null,
          dateDebut,
          observations: texte(observations),
        })
        onFait()
      }}
    >
      <Choix libelle="Confier à" valeur={type} onChange={setType} libelles={{ AGENT: 'Un agent', DIRECTION: 'Une direction ou un service' }} />
      {type === 'AGENT' ? (
        <ChoixAgent libelle="Agent" valeur={agentId} onChange={setAgentId} requis />
      ) : (
        <ChoixEntite libelle="Direction ou service" entites={entites ?? []} valeur={directionId} onChange={setDirectionId} />
      )}
      <Champ libelle="Remis le" type="date" required max={aujourdhuiIso()} valeur={dateDebut} onChange={setDateDebut} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}

/** Restitution du véhicule par celui qui l'utilisait. */
export function DialogueRestitution({ vehicule: v, onFermer, onFait }: { vehicule: FicheVehicule } & Suite) {
  const [date, setDate] = useState(aujourdhuiIso())
  const [observations, setObservations] = useState('')
  return (
    <FormulaireDialogue
      titre={`Restitution de ${v.immatriculation}`}
      icone="entree"
      teinte="vert"
      intro={`${v.affectation?.beneficiaire} rend le véhicule : il redevient disponible.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/parc/${v.id}/restitution`, { date, observations: texte(observations) })
        onFait()
      }}
    >
      <Champ libelle="Rendu le" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      <Texte libelle="État du véhicule" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}

/** Relevé du compteur (D-48), ou correction motivée d'une erreur de saisie. */
export function DialogueReleve({
  vehiculeId,
  libelle,
  kilometrage,
  correction = false,
  onFermer,
  onFait,
}: { vehiculeId: number; libelle: string; kilometrage: number; correction?: boolean } & Suite) {
  const [valeur, setValeur] = useState('')
  const [date, setDate] = useState(aujourdhuiIso())
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={correction ? `Corriger le compteur de ${libelle}` : `Relever le compteur de ${libelle}`}
      icone="horloge"
      teinte={correction ? 'ambre' : 'sarcelle'}
      intro={`Dernier kilométrage connu : ${km(kilometrage)}.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(
          `/api/vehicules/parc/${vehiculeId}/${correction ? 'correction-compteur' : 'releves'}`,
          correction ? { kilometrage: nombre(valeur), motif } : { kilometrage: nombre(valeur), date },
        )
        onFait()
      }}
    >
      <Champ
        libelle="Kilométrage au compteur"
        type="number"
        required
        min={correction ? 0 : kilometrage}
        valeur={valeur}
        onChange={setValeur}
      />
      {correction ? (
        <Texte libelle="Motif de la correction" requis valeur={motif} onChange={setMotif} />
      ) : (
        <Champ libelle="Relevé le" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      )}
    </FormulaireDialogue>
  )
}

/** Réforme : le véhicule sort définitivement du parc. */
export function DialogueReforme({ vehicule: v, onFermer, onFait }: { vehicule: FicheVehicule } & Suite) {
  const [date, setDate] = useState(aujourdhuiIso())
  const [decision, setDecision] = useState('')
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={`Réformer ${v.immatriculation}`}
      libelleEnvoi="Réformer le véhicule"
      icone="alerte"
      teinte="brique"
      intro="Le véhicule sort du parc et sa fiche ne change plus. Son historique reste consultable."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/parc/${v.id}/reforme`, { date, decision, motif: texte(motif) })
        onFait()
      }}
    >
      <Champ libelle="Date" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      <Champ libelle="Référence de la décision" required maxLength={150} valeur={decision} onChange={setDecision} />
      <Texte libelle="Motif" valeur={motif} onChange={setMotif} />
    </FormulaireDialogue>
  )
}

/** Une réparation passe par une demande. */
const { REPARATION: _, ...SANS_REPARATION } = LIBELLES_ENTRETIEN

/** Prévoir un entretien, ou noter l'entrée au garage tout de suite (vidange, révision). */
export function DialogueEntretien({
  vehicule: v,
  entretien: e,
  onFermer,
  onFait,
}: { vehicule: FicheVehicule; entretien?: Entretien } & Suite) {
  const [type, setType] = useState<TypeEntretien>(e?.type ?? 'VIDANGE')
  const [enCours, setEnCours] = useState(false)
  const [dateDebut, setDateDebut] = useState(e?.dateDebut ?? aujourdhuiIso())
  const [dateFinPrevue, setDateFinPrevue] = useState(s(e?.dateFinPrevue))
  const [garage, setGarage] = useState(s(e?.garage))
  const [travaux, setTravaux] = useState(s(e?.travaux))
  return (
    <FormulaireDialogue
      titre={e ? "Modifier l'entretien" : `Entretien de ${v.immatriculation}`}
      icone="outil"
      teinte="ambre"
      intro="Pendant la période de l'entretien, le véhicule n'est pas proposé pour les missions."
      onFermer={onFermer}
      envoyer={async () => {
        const corps = { type, dateDebut, dateFinPrevue: texte(dateFinPrevue), garage: texte(garage), travaux, enCours, version: e?.version }
        await (e ? api.put(`/api/vehicules/entretiens/${e.id}`, corps) : api.post(`/api/vehicules/parc/${v.id}/entretiens`, corps))
        onFait()
      }}
    >
      <Choix libelle="Type" valeur={type} onChange={setType} libelles={e?.type === 'REPARATION' ? LIBELLES_ENTRETIEN : SANS_REPARATION} />
      {!e && (
        <label className="case">
          <input type="checkbox" checked={enCours} onChange={(x) => setEnCours(x.target.checked)} />
          Le véhicule est déjà au garage
        </label>
      )}
      <Champ
        libelle={enCours || e?.statut === 'EN_COURS' ? 'Entré au garage le' : 'Prévu le'}
        type="date"
        required
        max={enCours || e?.statut === 'EN_COURS' ? aujourdhuiIso() : undefined}
        valeur={dateDebut}
        onChange={setDateDebut}
      />
      <Champ libelle="Sortie prévue le" type="date" min={dateDebut} valeur={dateFinPrevue} onChange={setDateFinPrevue} />
      <Champ libelle="Garage" maxLength={150} valeur={garage} onChange={setGarage} />
      <Texte libelle="Travaux à faire" requis max={2000} valeur={travaux} onChange={setTravaux} />
    </FormulaireDialogue>
  )
}

/** Le véhicule reste dans le parc, sans mission ni bon, jusqu'à sa remise en service. */
export function DialogueHorsService({ vehicule: v, onFermer, onFait }: { vehicule: FicheVehicule } & Suite) {
  const [date, setDate] = useState(aujourdhuiIso())
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={`Mettre ${v.immatriculation} hors service`}
      libelleEnvoi="Mettre hors service"
      icone="alerte"
      teinte="brique"
      intro="Le véhicule ne pourra plus partir en mission ni recevoir de bons, jusqu'à sa remise en service."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/parc/${v.id}/statut`, { statut: 'HORS_SERVICE', motif, date })
        onFait()
      }}
    >
      <Champ libelle="Depuis le" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
      <Texte libelle="Motif" requis valeur={motif} onChange={setMotif} />
    </FormulaireDialogue>
  )
}

/** Sortie du garage : travaux faits, coût et prochaine échéance fixée par le garage (D-45). */
export function DialogueFinEntretien({ vehicule: v, entretien: e, onFermer, onFait }: { vehicule: FicheVehicule; entretien: Entretien } & Suite) {
  const [dateFin, setDateFin] = useState(aujourdhuiIso())
  const [kilometrage, setKilometrage] = useState('')
  const [travaux, setTravaux] = useState(e.travaux)
  const [cout, setCout] = useState('')
  const [prochainKilometrage, setProchainKilometrage] = useState('')
  const [prochaineDate, setProchaineDate] = useState('')
  const facture = useFacture('ENTRETIEN')
  return (
    <FormulaireDialogue
      titre={`${v.immatriculation} sort du garage`}
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : "Terminer l'entretien"}
      icone="valide"
      teinte="vert"
      intro="Reportez le prochain entretien fixé par le garage : vous serez prévenu avant l'échéance."
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        await facture.envoyer(async () => {
          await api.post(`/api/vehicules/entretiens/${e.id}/fin`, {
            dateFin,
            kilometrage: nombre(kilometrage),
            travaux,
            cout: nombre(cout),
            prochainKilometrage: nombre(prochainKilometrage),
            prochaineDate: texte(prochaineDate),
          })
          return e
        })
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <Champ libelle="Sorti le" type="date" required min={e.dateDebut} max={aujourdhuiIso()} valeur={dateFin} onChange={setDateFin} />
          <Champ
            libelle="Kilométrage au compteur"
            type="number"
            required
            min={v.kilometrage}
            aide={`Dernier connu : ${km(v.kilometrage)}`}
            valeur={kilometrage}
            onChange={setKilometrage}
          />
          <Texte libelle="Travaux faits" requis max={2000} valeur={travaux} onChange={setTravaux} />
          <Champ libelle="Coût (HTG)" type="number" min={0} step="0.01" valeur={cout} onChange={setCout} />
          <Champ libelle="Prochain entretien à (km)" type="number" min={0} valeur={prochainKilometrage} onChange={setProchainKilometrage} />
          <Champ libelle="Ou avant le" type="date" min={dateFin} valeur={prochaineDate} onChange={setProchaineDate} />
          {facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Pièce usagée changée : batterie, pneu (D-46) ou autre. */
export function DialogueRemplacement({
  vehicule: v,
  remplacement: r,
  onFermer,
  onFait,
}: { vehicule: FicheVehicule; remplacement?: Remplacement } & Suite) {
  const [type, setType] = useState<TypeRemplacement>(r?.type ?? 'BATTERIE')
  const [position, setPosition] = useState<PositionPneu>(r?.position ?? 'AVANT_GAUCHE')
  const [date, setDate] = useState(r?.date ?? aujourdhuiIso())
  const [f, setF] = useState({
    designation: s(r?.designation),
    quantite: s(r?.quantite ?? 1),
    kilometrage: r ? s(r.kilometrage) : s(v.kilometrage),
    reference: s(r?.reference),
    fournisseur: s(r?.fournisseur),
    cout: s(r?.cout),
    prochainKilometrage: s(r?.prochainKilometrage),
    prochaineDate: s(r?.prochaineDate),
  })
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  const precise = type !== 'BATTERIE' && type !== 'PNEU'
  const facture = useFacture('PIECE')
  return (
    <FormulaireDialogue
      titre={r ? 'Modifier la pièce changée' : `Pièce changée sur ${v.immatriculation}`}
      icone="outil"
      teinte="violet"
      intro="Indiquez quand remplacer de nouveau la pièce pour être prévenu à temps."
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        const corps = {
          type,
          position: type === 'PNEU' ? position : null,
          designation: precise ? texte(f.designation) : null,
          quantite: type === 'PNEU' ? 1 : nombre(f.quantite),
          date,
          kilometrage: nombre(f.kilometrage),
          reference: texte(f.reference),
          fournisseur: texte(f.fournisseur),
          cout: nombre(f.cout),
          prochainKilometrage: nombre(f.prochainKilometrage),
          prochaineDate: texte(f.prochaineDate),
          version: r?.version,
        }
        if (r) await api.put(`/api/vehicules/remplacements/${r.id}`, corps)
        else await facture.envoyer(() => api.post<Remplacement>(`/api/vehicules/parc/${v.id}/remplacements`, corps))
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <Choix libelle="Pièce" valeur={type} onChange={setType} libelles={LIBELLES_REMPLACEMENT} />
          {type === 'PNEU' && <Choix libelle="Position" valeur={position} onChange={setPosition} libelles={LIBELLES_POSITION} />}
          {precise && (
            <Champ
              libelle={type === 'AUTRE' ? 'Nom de la pièce' : 'Précision'}
              aide={type === 'AUTRE' ? undefined : 'Exemple : à huile, avant'}
              required={type === 'AUTRE'}
              maxLength={100}
              {...champ('designation')}
            />
          )}
          {type !== 'PNEU' && <Champ libelle="Quantité" type="number" required min={1} max={100} {...champ('quantite')} />}
          <Champ libelle="Changée le" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
          <Champ libelle="Kilométrage ce jour-là" type="number" min={0} {...champ('kilometrage')} />
          <Champ libelle="Marque et référence" maxLength={100} {...champ('reference')} />
          <Champ libelle="Fournisseur" maxLength={150} {...champ('fournisseur')} />
          <Champ libelle="Coût (HTG)" type="number" min={0} step="0.01" {...champ('cout')} />
          <Champ libelle="À remplacer de nouveau à (km)" type="number" min={0} {...champ('prochainKilometrage')} />
          <Champ libelle="Ou avant le" type="date" min={date} {...champ('prochaineDate')} />
          {!r && facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Assurance, vignette, plaque, vitres teintées, inspection (VEH-05). */
export function DialogueDocument({
  vehicule: v,
  document: d,
  onFermer,
  onFait,
}: { vehicule: FicheVehicule; document?: DocumentVehicule } & Suite) {
  const [type, setType] = useState<TypeDocument>(d?.type ?? 'ASSURANCE')
  const [scans, setScans] = useState<File[]>([])
  // Si un scan ne passe pas, un nouvel envoi reprend le papier déjà créé.
  const [cree, setCree] = useState<{ id: number; envoyes: Set<File> } | null>(null)
  const [f, setF] = useState({
    numero: s(d?.numero),
    organisme: s(d?.organisme),
    dateDebut: s(d?.dateDebut),
    dateEcheance: s(d?.dateEcheance),
    montant: s(d?.montant),
    observations: s(d?.observations),
  })
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  return (
    <FormulaireDialogue
      titre={d ? 'Modifier le papier' : `Papier de ${v.immatriculation}`}
      icone="document"
      teinte="bleu"
      libelleEnvoi={cree ? 'Envoyer les scans' : undefined}
      intro="Pour un renouvellement, ajoutez un nouveau papier : l'ancien reste dans l'historique."
      onFermer={cree ? onFait : onFermer}
      envoyer={async () => {
        const corps = {
          type,
          numero: texte(f.numero),
          organisme: texte(f.organisme),
          dateDebut: texte(f.dateDebut),
          dateEcheance: texte(f.dateEcheance),
          montant: nombre(f.montant),
          observations: texte(f.observations),
          version: d?.version,
        }
        if (d) {
          await api.put(`/api/vehicules/documents/${d.id}`, corps)
        } else {
          let papier = cree
          if (!papier) {
            const { id } = await api.post<DocumentVehicule>(`/api/vehicules/parc/${v.id}/documents`, corps)
            papier = { id, envoyes: new Set() }
            if (scans.length > 0) setCree(papier)
          }
          await envoyerFichiers(`/api/vehicules/documents/${papier.id}/scans`, scans, papier.envoyes)
        }
        onFait()
      }}
    >
      {cree ? (
        <>
          <p className="alerte alerte-info">Le papier est enregistré. Il reste à envoyer les scans.</p>
          <ChoixFichiers libelle="Scan ou photo du papier" onChange={setScans} />
        </>
      ) : (
        <>
          <Choix libelle="Papier" valeur={type} onChange={setType} libelles={LIBELLES_DOCUMENT} />
          <Champ libelle="Numéro" maxLength={100} {...champ('numero')} />
          <Champ libelle={type === 'ASSURANCE' ? 'Assureur' : 'Organisme'} maxLength={150} {...champ('organisme')} />
          <Champ libelle="Valable du" type="date" {...champ('dateDebut')} />
          <Champ libelle="Expire le" type="date" required min={f.dateDebut || undefined} {...champ('dateEcheance')} />
          <Champ libelle="Montant (HTG)" type="number" min={0} step="0.01" {...champ('montant')} />
          <Texte libelle="Observations" {...champ('observations')} />
          {!d && v.photo !== undefined && <ChoixFichiers libelle="Scan ou photo du papier" onChange={setScans} />}
        </>
      )}
    </FormulaireDialogue>
  )
}
