import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { ActionsLigne, ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import {
  LIBELLES_SANCTION,
  REGLES_SANCTION,
  aUnePeriode,
  dureeSanction,
  finProposee,
  sanctionsPossibles,
  type DisciplineVue,
  type SanctionVue,
  type TypeSanction,
} from './disciplineProtection.ts'
import type { CarriereVue, DroitsDossier } from './familleCarriere.ts'
import type { AgentDetail } from './types.ts'

/**
 * Sanctions inscrites au dossier. La mise en disponibilité d'office, saisie dans la carrière, y figure
 * aussi : elle ne se saisit pas deux fois.
 */
export default function OngletDiscipline({
  agent,
  carriere,
  droits,
  onDemande,
}: {
  agent: AgentDetail
  carriere: CarriereVue | null
  droits?: DroitsDossier
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agent.id}/sanctions`
  const { donnees, erreur, recharger } = useDonnees<DisciplineVue>(url)
  const [ouvert, setOuvert] = useState<SanctionVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<SanctionVue | null>(null)
  const dOffice = carriere?.evenements.filter((e) => e.motifDisponibilite === 'DISCIPLINE') ?? []
  const sanctions = donnees?.sanctions ?? []

  return (
    <div role="tabpanel" aria-label="Discipline" className="panneau-onglet teinte-brique">
      {droits?.gerer && !donnees?.masquee && (
        <div className="barre-onglet">
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter une sanction
          </button>
        </div>
      )}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.masquee && (
        <p className="alerte alerte-info">La discipline n'est visible que par l'agent et la RH.</p>
      )}
      {donnees && !donnees.masquee && sanctions.length + dOffice.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune sanction au dossier</strong>
          <span className="discret">Un avertissement n'est pas inscrit au dossier (décret de 2005, art. 189).</span>
        </div>
      )}
      {donnees && !donnees.masquee && sanctions.length + dOffice.length > 0 && (
        <ol className="frise">
          {sanctions.map((s) => (
            <li key={s.id}>
              <div className="frise-dates">{dateFr(s.dateDecision)}</div>
              <div className="frise-corps">
                <strong>{LIBELLES_SANCTION[s.type]}</strong>
                {dureeSanction(s) && <span>{dureeSanction(s)}</span>}
                <span>Motif : {s.motif}</span>
                <span className="discret">
                  {[
                    s.autorite && `Décidée par ${s.autorite}`,
                    s.acte && `Acte : ${s.acte}`,
                    s.dateNotification && `Notifiée le ${dateFr(s.dateNotification)}`,
                  ]
                    .filter(Boolean)
                    .join(' · ')}
                </span>
                {s.recours && <span className="discret">Recours : {s.recours}</span>}
                {s.type === 'BLAME' && (
                  <span className="discret">
                    {s.effacementPrevu
                      ? `S'efface le ${dateFr(s.effacementPrevu)} si aucune autre sanction n'intervient`
                      : 'Reste au dossier : une autre sanction est intervenue dans les trois ans'}
                  </span>
                )}
              </div>
              <ActionsLigne droits={droits} onModifier={() => setOuvert(s)} onRetirer={() => setARetirer(s)} />
            </li>
          ))}
          {dOffice.map((e) => (
            <li key={`carriere-${e.id}`}>
              <div className="frise-dates">
                {dateFr(e.dateEffet)}
                {e.dateFin && ` → ${dateFr(e.dateFin)}`}
              </div>
              <div className="frise-corps">
                <strong>Mise en disponibilité d'office</strong>
                {e.observations && <span>{e.observations}</span>}
                <span className="discret">
                  {e.acte && `Acte : ${e.acte} · `}Enregistrée dans l'onglet Carrière
                </span>
              </div>
            </li>
          ))}
        </ol>
      )}
      {ouvert && (
        <FormulaireSanction
          url={url}
          agent={agent}
          sanction={ouvert === 'nouveau' ? undefined : ouvert}
          demande={ouvert !== 'nouveau' && !droits?.modifier}
          onFermer={() => setOuvert(null)}
          onFait={(demandee) => {
            setOuvert(null)
            if (demandee) onDemande()
            else recharger()
          }}
        />
      )}
      {aRetirer && (
        <ConfirmationRetrait
          titre="Retirer cette sanction ?"
          objet={`${LIBELLES_SANCTION[aRetirer.type]} du ${dateFr(aRetirer.dateDecision)}`}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`${url}/${aRetirer.id}`)
            setARetirer(null)
            recharger()
          }}
        >
          À retirer si elle a été saisie par erreur ou annulée après un recours.
        </ConfirmationRetrait>
      )}
    </div>
  )
}

/** Ajout ou modification d'une sanction ; les choix dépendent du statut d'emploi de l'agent. */
function FormulaireSanction({
  url,
  agent,
  sanction,
  demande,
  onFermer,
  onFait,
}: {
  url: string
  agent: AgentDetail
  sanction?: SanctionVue
  demande: boolean
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const possibles = sanctionsPossibles(agent.statutEmploi)
  // Une sanction déjà inscrite garde son type, même si l'agent a changé de statut depuis.
  const types = sanction && !possibles.includes(sanction.type) ? [sanction.type, ...possibles] : possibles
  const [type, setType] = useState<TypeSanction>(sanction?.type ?? 'BLAME')
  const [dateDecision, setDateDecision] = useState(sanction?.dateDecision ?? '')
  const [dateNotification, setDateNotification] = useState(sanction?.dateNotification ?? '')
  const [motif, setMotif] = useState(sanction?.motif ?? '')
  const [dateDebut, setDateDebut] = useState(sanction?.dateDebut ?? '')
  const [dateFin, setDateFin] = useState(sanction?.dateFin ?? '')
  const [jours, setJours] = useState(String(sanction?.joursRetenus ?? 1))
  const [autorite, setAutorite] = useState(sanction?.autorite ?? '')
  const [acte, setActe] = useState(sanction?.acte ?? '')
  const [recours, setRecours] = useState(sanction?.recours ?? '')
  const periode = aUnePeriode(type)
  const suspension = periode && type !== 'PREVUE_AU_CONTRAT'

  // Envoie la sanction, ou une demande de modification si l'agent connecté ne peut pas modifier lui-même.
  const envoyer = async (motifDemande: string | null) => {
    const saisie = {
      type,
      dateDecision,
      dateNotification: dateNotification || null,
      motif,
      dateDebut: (periode && dateDebut) || null,
      dateFin: (periode && dateFin) || null,
      joursRetenus: type === 'RETENUE_TRAITEMENT' ? Number(jours) : null,
      autorite: autorite || null,
      acte: acte || null,
      recours: recours || null,
    }
    if (sanction && demande)
      await api.post(`${url}/${sanction.id}/demandes-modification`, { saisie, motif: motifDemande })
    else if (sanction) await api.put(`${url}/${sanction.id}?version=${sanction.version}`, saisie)
    else await api.post(url, saisie)
    onFait(demande)
  }

  return (
    <FormulaireRubrique
      titre={
        sanction ? (demande ? 'Demander une modification de la sanction' : 'Modifier la sanction') : 'Ajouter une sanction'
      }
      libelle={sanction ? 'Enregistrer' : 'Ajouter'}
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="alerte" teinte="brique">
        Visible seulement par l'agent et la RH. Une mise en disponibilité d'office s'enregistre dans l'onglet Carrière et
        apparaît ici. La décision signée se range dans les pièces.
      </Intro>
      <label>
        Sanction
        <select
          value={type}
          onChange={(e) => {
            const t = e.target.value as TypeSanction
            setType(t)
            setDateFin(finProposee(t, dateDebut))
          }}
        >
          {types.map((t) => (
            <option key={t} value={t}>
              {LIBELLES_SANCTION[t]}
            </option>
          ))}
        </select>
      </label>
      <p className="discret">{REGLES_SANCTION[type]}</p>
      <label>
        <span>
          Date de la décision <Requis />
        </span>
        <input type="date" required max={aujourdhuiIso()} value={dateDecision} onChange={(e) => setDateDecision(e.target.value)} />
      </label>
      {type === 'RETENUE_TRAITEMENT' && (
        <label>
          <span>
            Jours de traitement retenus <Requis />
          </span>
          <input type="number" required min={1} max={5} value={jours} onChange={(e) => setJours(e.target.value)} />
        </label>
      )}
      {periode && (
        <>
          <label>
            <span>Du {suspension && <Requis />}</span>
            <input
              type="date"
              required={suspension}
              value={dateDebut}
              onChange={(e) => {
                setDateDebut(e.target.value)
                if (suspension) setDateFin(finProposee(type, e.target.value))
              }}
            />
          </label>
          <label>
            <span>Au {suspension && <Requis />}</span>
            <input
              type="date"
              required={suspension}
              min={dateDebut || undefined}
              value={dateFin}
              onChange={(e) => setDateFin(e.target.value)}
            />
          </label>
        </>
      )}
      <label>
        <span>
          Motif de la sanction <Requis />
        </span>
        <textarea required rows={3} maxLength={1000} value={motif} onChange={(e) => setMotif(e.target.value)} />
      </label>
      <label>
        Décidée par
        <input
          maxLength={150}
          value={autorite}
          placeholder="Ex. : Directeur général"
          onChange={(e) => setAutorite(e.target.value)}
        />
      </label>
      <label>
        Référence de la décision
        <input maxLength={150} value={acte} onChange={(e) => setActe(e.target.value)} />
      </label>
      <label>
        Notifiée à l'agent le
        <input
          type="date"
          min={dateDecision || undefined}
          max={aujourdhuiIso()}
          value={dateNotification}
          onChange={(e) => setDateNotification(e.target.value)}
        />
      </label>
      <label>
        Recours et suite donnée
        <input maxLength={500} value={recours} onChange={(e) => setRecours(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}
