import { useState, type FormEvent, type ReactNode } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import type { Teinte } from '../composants/Fiche.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import type { NomIcone } from '../composants/Icone.tsx'
import { aujourdhuiIso, messageErreur, useDonnees } from '../composants/outils.ts'
import { useEnvoiFactures } from '../composants/useEnvoiFactures.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import {
  LIBELLES_BENEFICIAIRE,
  LIBELLES_NATURE,
  type AgentChoix,
  type FicheBien,
  type Intervention,
  type Lieu,
  type Maintenance,
  type NatureMaintenance,
  type TypeBeneficiaire,
} from './types.ts'

const vide = (v: string) => (v.trim() === '' ? null : v.trim())

/** Formulaire commun : envoi, message d'erreur, boutons. */
export function FormulaireDialogue({
  titre,
  onFermer,
  envoyer,
  libelleEnvoi = 'Enregistrer',
  icone,
  teinte = 'bleu',
  intro,
  children,
}: {
  titre: string
  onFermer: () => void
  envoyer: () => Promise<void>
  libelleEnvoi?: string
  /** Vignette du bandeau d'introduction (avec `intro`). */
  icone?: NomIcone
  teinte?: Teinte
  /** Phrase d'introduction : ce que le formulaire va faire. */
  intro?: ReactNode
  children: ReactNode
}) {
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setEnvoi(true)
    try {
      await envoyer()
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnvoi(false)
    }
  }
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        {icone && (
          <Intro icone={icone} teinte={teinte}>
            {intro}
          </Intro>
        )}
        {children}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" disabled={envoi}>
            {envoi ? 'Envoi…' : libelleEnvoi}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Affecter le bien à un agent, une entité ou un lieu (RG-25). */
export function DialogueAffectation({ bien, onFermer, onFait }: { bien: FicheBien; onFermer: () => void; onFait: () => void }) {
  const [type, setType] = useState<TypeBeneficiaire>('AGENT')
  const [beneficiaireId, setBeneficiaireId] = useState<number | null>(null)
  const [recherche, setRecherche] = useState('')
  const [dateDebut, setDateDebut] = useState(aujourdhuiIso())
  const [observations, setObservations] = useState('')
  const { donnees: agents } = useDonnees<AgentChoix[]>(
    type === 'AGENT' ? `/api/patrimoine/agents?q=${encodeURIComponent(recherche.trim())}` : null,
  )
  const { donnees: entites } = useDonnees<EntiteVue[]>(type === 'DIRECTION' ? '/api/organigramme' : null)
  const { donnees: lieux } = useDonnees<Lieu[]>(type === 'LIEU' ? '/api/patrimoine/lieux' : null)

  return (
    <FormulaireDialogue
      titre={`Affecter ${bien.numeroInventaire}`}
      onFermer={onFermer}
      icone="personne"
      teinte="bleu"
      intro={`${bien.designation} passe sous la responsabilité de son bénéficiaire, qui le restituera avant son départ.`}
      envoyer={async () => {
        await api.post(`/api/patrimoine/biens/${bien.id}/affectations`, {
          type,
          beneficiaireId,
          dateDebut,
          observations: vide(observations),
        })
        onFait()
      }}
    >
      <label>
        Confier à
        <select
          value={type}
          onChange={(e) => {
            setType(e.target.value as TypeBeneficiaire)
            setBeneficiaireId(null)
          }}
        >
          {(Object.keys(LIBELLES_BENEFICIAIRE) as TypeBeneficiaire[]).map((t) => (
            <option key={t} value={t}>
              {LIBELLES_BENEFICIAIRE[t]}
            </option>
          ))}
        </select>
      </label>
      {type === 'AGENT' && (
        <>
          <label>
            Rechercher un agent (nom ou matricule)
            <input type="search" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
          </label>
          <label>
            Agent
            <select
              value={beneficiaireId ?? ''}
              required
              onChange={(e) => setBeneficiaireId(e.target.value === '' ? null : Number(e.target.value))}
            >
              <option value="">— Choisir —</option>
              {agents?.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.nomComplet} ({a.matricule}){a.direction ? ` – ${a.direction}` : ''}
                </option>
              ))}
            </select>
          </label>
        </>
      )}
      {type === 'DIRECTION' && entites && (
        <ChoixEntite libelle="Entité" entites={entites} valeur={beneficiaireId} onChange={setBeneficiaireId} />
      )}
      {type === 'LIEU' && (
        <label>
          Lieu
          <select
            value={beneficiaireId ?? ''}
            required
            onChange={(e) => setBeneficiaireId(e.target.value === '' ? null : Number(e.target.value))}
          >
            <option value="">— Choisir —</option>
            {lieux
              ?.filter((l) => l.actif)
              .map((l) => (
                <option key={l.id} value={l.id}>
                  {l.libelle}
                </option>
              ))}
          </select>
        </label>
      )}
      <label>
        À partir du
        <input type="date" value={dateDebut} required onChange={(e) => setDateDebut(e.target.value)} />
      </label>
      <label>
        Observations (état du bien remis…)
        <textarea value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireDialogue>
  )
}

/** Restitution du bien en cours d'affectation. */
export function DialogueRestitution({ bien, onFermer, onFait }: { bien: FicheBien; onFermer: () => void; onFait: () => void }) {
  const [dateFin, setDateFin] = useState(aujourdhuiIso())
  const [observations, setObservations] = useState('')
  const a = bien.affectationEnCours!
  return (
    <FormulaireDialogue
      titre={`Restitution de ${bien.numeroInventaire}`}
      onFermer={onFermer}
      icone="entree"
      teinte="vert"
      intro={`Bien confié à ${a.beneficiaire} depuis le ${a.dateDebut.split('-').reverse().join('/')}.`}
      envoyer={async () => {
        await api.post(`/api/patrimoine/affectations/${a.id}/restitution`, { dateFin, observations: vide(observations) })
        onFait()
      }}
    >
      <label>
        Rendu le
        <input type="date" value={dateFin} required onChange={(e) => setDateFin(e.target.value)} />
      </label>
      <label>
        État au retour
        <textarea value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireDialogue>
  )
}

/** Réforme du bien : sortie définitive de l'inventaire, sur décision. */
export function DialogueReforme({ bien, onFermer, onFait }: { bien: FicheBien; onFermer: () => void; onFait: () => void }) {
  const [date, setDate] = useState(aujourdhuiIso())
  const [decision, setDecision] = useState('')
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={`Réformer ${bien.numeroInventaire}`}
      libelleEnvoi="Réformer le bien"
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/patrimoine/biens/${bien.id}/reforme`, {
          date,
          decision: vide(decision),
          motif: vide(motif),
          version: bien.version,
        })
        onFait()
      }}
    >
      <label>
        Date de la réforme
        <input type="date" value={date} required onChange={(e) => setDate(e.target.value)} />
      </label>
      <label>
        Référence de la décision
        <input value={decision} required onChange={(e) => setDecision(e.target.value)} />
      </label>
      <label>
        Motif
        <textarea value={motif} required onChange={(e) => setMotif(e.target.value)} />
      </label>
    </FormulaireDialogue>
  )
}

/** Maintenance préventive ou corrective (INF-06), liée au besoin à une demande d'intervention. */
export function DialogueMaintenance({
  bien,
  interventions,
  onFermer,
  onFait,
}: {
  bien: FicheBien
  interventions: Intervention[]
  onFermer: () => void
  onFait: () => void
}) {
  const [nature, setNature] = useState<NatureMaintenance>('CORRECTIVE')
  const [interventionId, setInterventionId] = useState<number | null>(null)
  const [dateDebut, setDateDebut] = useState(aujourdhuiIso())
  const [dateFin, setDateFin] = useState('')
  const [prestataire, setPrestataire] = useState('')
  const [description, setDescription] = useState('')
  const [cout, setCout] = useState('')
  const facture = useEnvoiFactures<Maintenance>((m) => `/api/patrimoine/maintenances/${m.id}/factures`)
  const ouvertes = interventions.filter((i) => i.statut === 'OUVERTE' || i.statut === 'EN_COURS')
  return (
    <FormulaireDialogue
      titre={`Maintenance de ${bien.numeroInventaire}`}
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      icone="outil"
      teinte="ambre"
      intro="Le bien passe « en réparation » tant que la maintenance n'est pas terminée."
      envoyer={async () => {
        await facture.envoyer(() =>
          api.post<Maintenance>(`/api/patrimoine/biens/${bien.id}/maintenances`, {
            interventionId,
            nature,
            dateDebut,
            dateFin: vide(dateFin),
            prestataire: vide(prestataire),
            description: vide(description),
            cout: vide(cout) === null ? null : Number(cout),
          }),
        )
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <label>
            Nature
            <select value={nature} onChange={(e) => setNature(e.target.value as NatureMaintenance)}>
              {(Object.keys(LIBELLES_NATURE) as NatureMaintenance[]).map((n) => (
                <option key={n} value={n}>
                  {LIBELLES_NATURE[n]}
                </option>
              ))}
            </select>
          </label>
          {ouvertes.length > 0 && (
            <label>
              Demande d'intervention
              <select
                value={interventionId ?? ''}
                onChange={(e) => setInterventionId(e.target.value === '' ? null : Number(e.target.value))}
              >
                <option value="">Aucune</option>
                {ouvertes.map((i) => (
                  <option key={i.id} value={i.id}>
                    {i.objet}
                  </option>
                ))}
              </select>
            </label>
          )}
          <div className="grille-2">
            <label>
              Début
              <input type="date" value={dateDebut} required onChange={(e) => setDateDebut(e.target.value)} />
            </label>
            <label>
              Fin (si terminée)
              <input type="date" value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
            </label>
          </div>
          <label>
            Prestataire (vide si fait en interne)
            <input value={prestataire} onChange={(e) => setPrestataire(e.target.value)} />
          </label>
          <label>
            Travaux
            <textarea value={description} onChange={(e) => setDescription(e.target.value)} />
          </label>
          <label>
            Coût (HTG)
            <input type="number" step="0.01" min="0" value={cout} onChange={(e) => setCout(e.target.value)} />
          </label>
          {facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Fin d'une maintenance : le bien revient en service. */
export function DialogueFinMaintenance({
  maintenance,
  onFermer,
  onFait,
}: {
  maintenance: Maintenance
  onFermer: () => void
  onFait: () => void
}) {
  const [dateFin, setDateFin] = useState(aujourdhuiIso())
  const [cout, setCout] = useState(maintenance.cout == null ? '' : String(maintenance.cout))
  const facture = useEnvoiFactures<Maintenance>((m) => `/api/patrimoine/maintenances/${m.id}/factures`)
  return (
    <FormulaireDialogue
      titre="Terminer la maintenance"
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      icone="valide"
      teinte="vert"
      intro="Le bien redevient « en service » une fois la maintenance terminée."
      envoyer={async () => {
        await facture.envoyer(() =>
          api.post<Maintenance>(`/api/patrimoine/maintenances/${maintenance.id}/fin`, {
            dateFin,
            cout: vide(cout) === null ? null : Number(cout),
          }),
        )
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <label>
            Terminée le
            <input type="date" value={dateFin} required onChange={(e) => setDateFin(e.target.value)} />
          </label>
          <label>
            Coût (HTG)
            <input type="number" step="0.01" min="0" value={cout} onChange={(e) => setCout(e.target.value)} />
          </label>
          {facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}
