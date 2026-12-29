import { useState } from 'react'
import { api } from '../api/client.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import { Requis } from '../composants/Formulaire.tsx'
import { useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import {
  corpsOrganisation,
  organisationDe,
  trimestre as libelleTrimestre,
  TRIMESTRES,
  type AgentFormation,
  type BesoinReleve,
  type FormationPrevue,
  type Organisation,
  type PlanFormation,
} from './planFormation.ts'
import type { EntiteVue } from './types.ts'

/** Champs communs à la proposition, à l'organisation et à la réalisation. */
export function ChampsOrganisation({
  plan,
  valeur,
  onChange,
  datesRequises = false,
  finMax,
}: {
  plan: PlanFormation
  valeur: Organisation
  onChange: (o: Organisation) => void
  datesRequises?: boolean
  finMax?: string
}) {
  const requises = datesRequises || !!valeur.dateDebut || !!valeur.dateFin
  return (
    <>
      <label>
        Organisme de formation
        <input maxLength={200} value={valeur.organisme} onChange={(e) => onChange({ ...valeur, organisme: e.target.value })} />
      </label>
      <label>
        Lieu
        <input
          maxLength={150}
          placeholder="Ville, pays ou en ligne"
          value={valeur.lieu}
          onChange={(e) => onChange({ ...valeur, lieu: e.target.value })}
        />
      </label>
      <label>
        <span>Début {datesRequises && <Requis />}</span>
        <input
          type="date"
          required={requises}
          min={plan.debut}
          max={finMax && finMax < plan.fin ? finMax : plan.fin}
          value={valeur.dateDebut}
          onChange={(e) => onChange({ ...valeur, dateDebut: e.target.value })}
        />
      </label>
      <label>
        <span>Fin {datesRequises && <Requis />}</span>
        <input
          type="date"
          required={requises}
          min={valeur.dateDebut || plan.debut}
          max={finMax}
          value={valeur.dateFin}
          onChange={(e) => onChange({ ...valeur, dateFin: e.target.value })}
        />
      </label>
    </>
  )
}

/** Ajoute un agent à une liste avec un seul champ de recherche ; le champ se vide après chaque choix. */
export function AjoutAgent({
  agents,
  exclus,
  onAjout,
}: {
  agents: AgentFormation[] | null
  exclus: number[]
  onAjout: (a: AgentFormation) => void
}) {
  const options = agents
    ?.filter((a) => !exclus.includes(a.id))
    .map((a) => ({ id: a.id, libelle: a.nom, detail: [a.poste, a.direction].filter(Boolean).join(', ') }))
  return (
    <ChoixListe
      key={exclus.length}
      libelle="Ajouter un agent"
      options={options ?? null}
      valeur={null}
      onChange={(id) => {
        const a = agents?.find((x) => x.id === id)
        if (a) onAjout(a)
      }}
      requis={false}
    />
  )
}

/** Proposition d'une formation par la direction, ou ajout et correction par la RH. */
export default function FormulaireFormation({
  plan,
  formation,
  besoin,
  onFermer,
  onFait,
}: {
  plan: PlanFormation
  formation: FormationPrevue | null
  /** Besoin noté dans une évaluation, repris dans la proposition. */
  besoin: BesoinReleve | null
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/formations-prevues/entites')
  const { donnees: agents } = useDonnees<AgentFormation[]>('/api/rh/formations-prevues/agents')
  const [directionId, setDirectionId] = useState<number | null>(formation?.directionId ?? besoin?.directionId ?? null)
  const [intitule, setIntitule] = useState(formation?.intitule ?? '')
  const [objectif, setObjectif] = useState(formation?.objectif ?? besoin?.besoin.slice(0, 1000) ?? '')
  const [nature, setNature] = useState<string>(formation?.nature ?? '')
  const [etranger, setEtranger] = useState(formation?.etranger ?? false)
  const [trimestre, setTrimestre] = useState(String(formation?.trimestre ?? ''))
  const [organisation, setOrganisation] = useState(() => organisationDe(formation))
  const [nombre, setNombre] = useState(String(formation?.nombre ?? 1))
  const [cout, setCout] = useState(formation?.cout?.toString() ?? '')
  const [choisis, setChoisis] = useState<number[]>(
    formation?.participants.map((p) => p.id) ?? (besoin ? [besoin.agentId] : []),
  )
  const connus = [...(formation?.participants ?? []), ...(agents ?? [])]
  const designer = (ids: number[]) => {
    setChoisis(ids)
    if (ids.length > Number(nombre)) setNombre(String(ids.length))
  }

  return (
    <FormulaireRubrique
      titre={formation ? 'Modifier la formation' : `Proposer une formation pour ${plan.libelle}`}
      libelle={formation ? 'Enregistrer' : 'Proposer'}
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          directionId,
          intitule: intitule.trim(),
          objectif: objectif.trim(),
          nature,
          etranger,
          trimestre: Number(trimestre),
          ...corpsOrganisation(organisation),
          nombre: Number(nombre),
          cout: cout === '' ? null : Number(cout),
          participants: choisis,
          version: formation?.version ?? null,
        }
        if (formation) {
          await api.put(`/api/rh/formations-prevues/${formation.id}`, corps)
          onFait('Formation modifiée.')
        } else {
          const r = await api.post<{ etat: string }>(`/api/rh/plans-formation/${plan.exercice}/formations`, corps)
          onFait(r.etat === 'RETENUE' ? 'Formation ajoutée au plan.' : 'Formation proposée : la RH la retient ou l\'écarte.')
        }
      }}
    >
      <label>
        <span>
          Intitulé <Requis />
        </span>
        <input
          required
          maxLength={200}
          placeholder="Ex. : Contrôle des compagnies d'assurances"
          value={intitule}
          onChange={(e) => setIntitule(e.target.value)}
        />
      </label>
      {entites && <ChoixEntite libelle="Direction ou service" entites={entites} valeur={directionId} onChange={setDirectionId} />}
      <label>
        <span>
          Besoin du service <Requis />
        </span>
        <textarea
          required
          maxLength={1000}
          rows={3}
          placeholder="Ce que les agents sauront faire après la formation"
          value={objectif}
          onChange={(e) => setObjectif(e.target.value)}
        />
      </label>
      <label>
        <span>
          Nature <Requis />
        </span>
        <select required value={nature} onChange={(e) => setNature(e.target.value)}>
          <option value="">— Choisir —</option>
          <option value="PERFECTIONNEMENT">Perfectionnement : améliorer une spécialité déjà acquise</option>
          <option value="FORMATION">Formation : acquérir une nouvelle compétence</option>
        </select>
      </label>
      <label>
        <span>
          Trimestre prévu <Requis />
        </span>
        <select required value={trimestre} onChange={(e) => setTrimestre(e.target.value)}>
          <option value="">— Choisir —</option>
          {TRIMESTRES.map((_, i) => (
            <option key={i} value={i + 1}>
              {libelleTrimestre(i + 1)}
            </option>
          ))}
        </select>
      </label>
      <label>
        <span>
          Nombre d'agents à former <Requis />
        </span>
        <input
          type="number"
          required
          min={Math.max(1, choisis.length)}
          max={999}
          value={nombre}
          onChange={(e) => setNombre(e.target.value)}
        />
      </label>
      <label>
        Coût total estimé (HTG), 0 si la formation est gratuite
        <input type="number" min={0} max={1000000000} step="0.01" value={cout} onChange={(e) => setCout(e.target.value)} />
      </label>
      <fieldset className="pleine-largeur">
        <legend>Agents désignés (facultatif)</legend>
        <AjoutAgent agents={agents} exclus={choisis} onAjout={(a) => designer([...choisis, a.id])} />
        {choisis.length > 0 && (
          <ul className="agents-designes">
            {choisis.map((id) => {
              const a = connus.find((x) => x.id === id)
              return (
                <li key={id}>
                  <span>
                    {a?.nom ?? besoin?.agent}
                    {a?.recent && <span className="discret"> · moins de deux ans de service</span>}
                  </span>
                  <button type="button" className="lien" onClick={() => setChoisis(choisis.filter((x) => x !== id))}>
                    Retirer
                  </button>
                </li>
              )
            })}
          </ul>
        )}
        {choisis.some((id) => connus.find((x) => x.id === id)?.recent) && (
          <p className="aide">
            La formation est garantie après deux ans de service (décret du 17 mai 2005, art. 115). Avant, la RH apprécie.
          </p>
        )}
      </fieldset>
      <ChampsOrganisation plan={plan} valeur={organisation} onChange={setOrganisation} />
      <label className="case">
        <input type="checkbox" checked={etranger} onChange={(e) => setEtranger(e.target.checked)} />
        Formation à l'étranger
      </label>
    </FormulaireRubrique>
  )
}
