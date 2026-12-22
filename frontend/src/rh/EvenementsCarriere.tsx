import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr } from '../composants/outils.ts'
import { ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import {
  LIBELLES_EVENEMENT,
  LIBELLES_MOTIF_DISPONIBILITE,
  plusMois,
  regleDuree,
  typesPossibles,
  type CarriereVue,
  type DroitsDossier,
  type EvenementVue,
  type MotifDisponibilite,
  type TypeEvenement,
} from './familleCarriere.ts'
import type { AgentDetail } from './types.ts'

/** Événements de carrière : stage, titularisation, promotions, détachement, disponibilité. */
export default function EvenementsCarriere({
  agent,
  carriere,
  droits,
  onChange,
  onDossierModifie,
  onDemande,
}: {
  agent: AgentDetail
  carriere: CarriereVue
  droits?: DroitsDossier
  onChange: () => void
  /** Le statut ou le poste du dossier a changé avec l'événement. */
  onDossierModifie: () => void
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agent.id}/carriere`
  const [ouvert, setOuvert] = useState<EvenementVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<EvenementVue | null>(null)
  const changer = droits?.modifier || droits?.proposer

  return (
    <section>
      <div className="barre-onglet">
        <h3>Événements de carrière</h3>
        {droits?.gerer && (
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter un événement
          </button>
        )}
      </div>
      {agent.statutEmploi === 'STAGIAIRE' && (
        <p className="alerte alerte-info">
          Stage commencé le {dateFr(agent.dateEntree)} : titularisation possible à partir du{' '}
          {dateFr(plusMois(agent.dateEntree, 3))}, et au plus tard le {dateFr(plusMois(agent.dateEntree, 6))} sauf
          prolongation (décret de 2005, art. 59 et 63).
        </p>
      )}
      {carriere.evenements.length === 0 ? (
        <div className="etat-vide">
          <strong>Aucun événement saisi</strong>
          <span className="discret">Titularisation, promotion, détachement, mise en disponibilité…</span>
        </div>
      ) : (
        <ol className="frise">
          {carriere.evenements.map((e) => (
            <li key={e.id}>
              <div className="frise-dates">
                {dateFr(e.dateEffet)}
                {e.dateFin && ` → ${dateFr(e.dateFin)}`}
              </div>
              <div className="frise-corps">
                <strong>{LIBELLES_EVENEMENT[e.type]}</strong>
                <span className="discret">
                  {[
                    e.motifDisponibilite && LIBELLES_MOTIF_DISPONIBILITE[e.motifDisponibilite],
                    e.organisme,
                    e.poste,
                    e.grade,
                  ]
                    .filter(Boolean)
                    .join(' · ')}
                </span>
                {e.acte && <span className="discret">Acte : {e.acte}</span>}
                {e.observations && <span className="discret">{e.observations}</span>}
              </div>
              {(changer || droits?.supprimer) && (
                <div className="frise-actions">
                  {changer && (
                    <button className="lien" onClick={() => setOuvert(e)}>
                      {droits?.modifier ? 'Modifier' : 'Demander une modification'}
                    </button>
                  )}{' '}
                  {droits?.supprimer && (
                    <button className="lien" onClick={() => setARetirer(e)}>
                      Retirer
                    </button>
                  )}
                </div>
              )}
            </li>
          ))}
        </ol>
      )}
      {ouvert && (
        <FormulaireEvenement
          url={url}
          agent={agent}
          evenement={ouvert === 'nouveau' ? undefined : ouvert}
          demande={ouvert !== 'nouveau' && !droits?.modifier}
          peutAppliquer={!!droits?.modifier}
          onFermer={() => setOuvert(null)}
          onFait={({ demandee, dossierModifie }) => {
            setOuvert(null)
            if (demandee) {
              onDemande()
              return
            }
            onChange()
            if (dossierModifie) onDossierModifie()
          }}
        />
      )}
      {aRetirer && (
        <ConfirmationRetrait
          titre="Retirer cet événement ?"
          objet={`${LIBELLES_EVENEMENT[aRetirer.type]} du ${dateFr(aRetirer.dateEffet)}`}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`${url}/${aRetirer.id}`)
            setARetirer(null)
            onChange()
          }}
        >
          À retirer seulement s'il a été saisi par erreur. Le statut et le poste du dossier ne changent pas.
        </ConfirmationRetrait>
      )}
    </section>
  )
}

function FormulaireEvenement({
  url,
  agent,
  evenement,
  demande,
  peutAppliquer,
  onFermer,
  onFait,
}: {
  url: string
  agent: AgentDetail
  evenement?: EvenementVue
  demande: boolean
  peutAppliquer: boolean
  onFermer: () => void
  onFait: (r: { demandee: boolean; dossierModifie: boolean }) => void
}) {
  const possibles = typesPossibles(agent.statutEmploi)
  const types = evenement && !possibles.includes(evenement.type) ? [...possibles, evenement.type] : possibles
  const [type, setType] = useState<TypeEvenement>(
    evenement?.type ?? (agent.statutEmploi === 'STAGIAIRE' ? 'TITULARISATION' : 'PROMOTION'),
  )
  const [dateEffet, setDateEffet] = useState(evenement?.dateEffet ?? '')
  const [dateFin, setDateFin] = useState(evenement?.dateFin ?? '')
  const [motif, setMotif] = useState<MotifDisponibilite | ''>(evenement?.motifDisponibilite ?? '')
  const [poste, setPoste] = useState(evenement?.poste ?? '')
  const [grade, setGrade] = useState(evenement?.grade ?? '')
  const [organisme, setOrganisme] = useState(evenement?.organisme ?? '')
  const [acte, setActe] = useState(evenement?.acte ?? '')
  const [observations, setObservations] = useState(evenement?.observations ?? '')
  const [appliquer, setAppliquer] = useState(true)

  const nomination = type === 'TITULARISATION' || type === 'PROMOTION'
  const avecFin = type === 'PROLONGATION_STAGE' || type === 'DETACHEMENT' || type === 'DISPONIBILITE'
  const finObligatoire = avecFin && motif !== 'DETENTION' && motif !== 'SUITE_MALADIE'
  const regle = regleDuree(type, motif)
  // Le dossier suit l'événement dès sa date d'effet, si l'utilisateur a le droit de le modifier.
  const changeLeDossier = type === 'TITULARISATION' || (type === 'PROMOTION' && poste.trim() !== '')
  const applicable =
    !evenement && peutAppliquer && changeLeDossier && dateEffet !== '' && dateEffet <= aujourdhuiIso()

  const envoyer = async (motifDemande: string | null) => {
    const saisie = {
      type,
      dateEffet,
      dateFin: avecFin && dateFin ? dateFin : null,
      motifDisponibilite: type === 'DISPONIBILITE' && motif ? motif : null,
      poste: nomination && poste ? poste : null,
      grade: nomination && grade ? grade : null,
      organisme: type === 'DETACHEMENT' && organisme ? organisme : null,
      acte: acte || null,
      observations: observations || null,
    }
    const reporte = applicable && appliquer
    if (evenement && demande) await api.post(`${url}/${evenement.id}/demandes-modification`, { saisie, motif: motifDemande })
    else if (evenement) await api.put(`${url}/${evenement.id}?version=${evenement.version}`, saisie)
    else await api.post(url, { ...saisie, appliquerAuDossier: reporte })
    onFait({ demandee: demande, dossierModifie: reporte })
  }

  return (
    <FormulaireRubrique
      titre={
        evenement
          ? demande
            ? "Demander une modification de l'événement"
            : "Modifier l'événement de carrière"
          : 'Ajouter un événement de carrière'
      }
      libelle={evenement ? 'Enregistrer' : 'Ajouter'}
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="frise" teinte="sarcelle">
        Les durées sont contrôlées d'après le décret du 17 mai 2005.
      </Intro>
      <label>
        Événement
        <select value={type} onChange={(e) => setType(e.target.value as TypeEvenement)}>
          {types.map((t) => (
            <option key={t} value={t}>
              {LIBELLES_EVENEMENT[t]}
            </option>
          ))}
        </select>
      </label>
      {type === 'DISPONIBILITE' && (
        <label>
          Motif de la disponibilité
          <select required value={motif} onChange={(e) => setMotif(e.target.value as MotifDisponibilite | '')}>
            <option value="">— Choisir —</option>
            {Object.entries(LIBELLES_MOTIF_DISPONIBILITE).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
      )}
      <label>
        <span>
          Date d'effet <Requis />
        </span>
        <input type="date" required value={dateEffet} onChange={(e) => setDateEffet(e.target.value)} />
      </label>
      {avecFin && (
        <label>
          <span>Date de fin prévue {finObligatoire && <Requis />}</span>
          <input type="date" required={finObligatoire} min={dateEffet} value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
        </label>
      )}
      {regle && <p className="aide">{regle}</p>}
      {type === 'DETACHEMENT' && (
        <label>
          <span>
            Administration d'accueil <Requis />
          </span>
          <input required maxLength={200} value={organisme} onChange={(e) => setOrganisme(e.target.value)} />
        </label>
      )}
      {nomination && (
        <>
          <label>
            Nouveau poste
            <input maxLength={150} value={poste} placeholder={agent.poste ?? ''} onChange={(e) => setPoste(e.target.value)} />
          </label>
          <label>
            Grade ou échelon
            <input maxLength={100} value={grade} onChange={(e) => setGrade(e.target.value)} />
          </label>
        </>
      )}
      <label>
        Acte (lettre, arrêté, décision)
        <input maxLength={150} value={acte} onChange={(e) => setActe(e.target.value)} />
      </label>
      <label>
        Observations
        <textarea rows={2} maxLength={500} value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
      {applicable && (
        <label className="case">
          <input type="checkbox" checked={appliquer} onChange={(e) => setAppliquer(e.target.checked)} />
          {type === 'TITULARISATION'
            ? `Mettre à jour le dossier : statut «\u00a0Fonctionnaire\u00a0»${poste.trim() ? ` et poste «\u00a0${poste.trim()}\u00a0»` : ''}`
            : `Mettre à jour le dossier : poste «\u00a0${poste.trim()}\u00a0»`}
        </label>
      )}
      {!evenement && changeLeDossier && !applicable && dateEffet !== '' && (
        <p className="aide">
          {peutAppliquer
            ? "La date d'effet est à venir : le statut et le poste du dossier seront à mettre à jour ce jour-là."
            : "Le statut et le poste du dossier ne changent pas : demandez ensuite la modification du dossier."}
        </p>
      )}
    </FormulaireRubrique>
  )
}
