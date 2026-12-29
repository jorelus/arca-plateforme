import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { ActionsLigne, ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import type { FormationVue } from './disciplineProtection.ts'
import type { DroitsDossier } from './familleCarriere.ts'
import { trimestre, type FormationAVenir } from './planFormation.ts'

/** Formations suivies par l'agent, de la plus récente à la plus ancienne. */
export default function RubriqueFormations({
  agentId,
  droits,
  onDemande,
}: {
  agentId: number
  droits?: DroitsDossier
  onDemande: () => void
}) {
  const url = `/api/rh/agents/${agentId}/formations`
  const { donnees: formations, erreur, recharger } = useDonnees<FormationVue[]>(url)
  const { donnees: aVenir } = useDonnees<FormationAVenir[]>(`/api/rh/agents/${agentId}/formations-a-venir`)
  const [ouvert, setOuvert] = useState<FormationVue | 'nouveau' | null>(null)
  const [aRetirer, setARetirer] = useState<FormationVue | null>(null)
  const certificats = formations?.filter((f) => f.certificatObtenu).length ?? 0

  return (
    <section aria-label="Formations suivies" className="teinte-ambre">
      <div className="barre-onglet">
        <h3>
          Formations suivies
          {certificats > 0 && (
            <span className="discret petit">
              {' '}
              {certificats} certificat{certificats > 1 ? 's' : ''} obtenu{certificats > 1 ? 's' : ''}
            </span>
          )}
        </h3>
        {droits?.gerer && (
          <button className="secondaire" onClick={() => setOuvert('nouveau')}>
            Ajouter une formation
          </button>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {aVenir && aVenir.length > 0 && (
        <div className="encart-teinte formations-a-venir">
          <strong>À venir, au plan de formation</strong>
          <ul>
            {aVenir.map((f) => (
              <li key={f.id}>
                {f.intitule}
                <span className="discret">
                  {' · '}
                  {f.dateDebut
                    ? `du ${dateFr(f.dateDebut)} au ${dateFr(f.dateFin)}`
                    : `de ${trimestre(f.trimestre)} (exercice ${f.exercice}), dates à fixer`}
                  {(f.organisme || f.lieu) && ` · ${[f.organisme, f.lieu].filter(Boolean).join(', ')}`}
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}
      {formations?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune formation saisie</strong>
          <span className="discret">Stages, séminaires, perfectionnement en Haïti ou à l'étranger…</span>
        </div>
      )}
      {formations && formations.length > 0 && (
        <ol className="frise">
          {formations.map((f) => (
            <li key={f.id}>
              <div className="frise-dates">
                {dateFr(f.dateDebut)}
                {f.dateFin && ` → ${dateFr(f.dateFin)}`}
              </div>
              <div className="frise-corps">
                <strong>{f.intitule}</strong>
                {(f.organisme || f.lieu) && (
                  <span className="discret">{[f.organisme, f.lieu].filter(Boolean).join(' · ')}</span>
                )}
                <span>
                  {f.certificatObtenu
                    ? `Certificat obtenu${f.certificat ? ` : ${f.certificat}` : ''}`
                    : !f.dateFin || f.dateFin >= aujourdhuiIso()
                      ? 'En cours'
                      : 'Sans certificat'}
                </span>
                {f.observations && <span className="discret">{f.observations}</span>}
              </div>
              <ActionsLigne droits={droits} onModifier={() => setOuvert(f)} onRetirer={() => setARetirer(f)} />
            </li>
          ))}
        </ol>
      )}
      {ouvert && (
        <FormulaireFormation
          url={url}
          formation={ouvert === 'nouveau' ? undefined : ouvert}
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
          titre="Retirer cette formation ?"
          objet={aRetirer.intitule}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`${url}/${aRetirer.id}`)
            setARetirer(null)
            recharger()
          }}
        >
          À retirer seulement si elle a été saisie par erreur. Les pièces du dossier ne changent pas.
        </ConfirmationRetrait>
      )}
    </section>
  )
}

/** Ajout ou modification d'une formation, ou demande de modification. */
function FormulaireFormation({
  url,
  formation,
  demande,
  onFermer,
  onFait,
}: {
  url: string
  formation?: FormationVue
  demande: boolean
  onFermer: () => void
  onFait: (demandee: boolean) => void
}) {
  const [intitule, setIntitule] = useState(formation?.intitule ?? '')
  const [organisme, setOrganisme] = useState(formation?.organisme ?? '')
  const [lieu, setLieu] = useState(formation?.lieu ?? '')
  const [dateDebut, setDateDebut] = useState(formation?.dateDebut ?? '')
  const [dateFin, setDateFin] = useState(formation?.dateFin ?? '')
  const [certificatObtenu, setCertificatObtenu] = useState(formation?.certificatObtenu ?? false)
  const [certificat, setCertificat] = useState(formation?.certificat ?? '')
  const [observations, setObservations] = useState(formation?.observations ?? '')

  const envoyer = async (motif: string | null) => {
    const saisie = {
      intitule,
      organisme: organisme || null,
      lieu: lieu || null,
      dateDebut,
      dateFin: dateFin || null,
      certificatObtenu,
      certificat: (certificatObtenu && certificat) || null,
      observations: observations || null,
    }
    if (formation && demande) await api.post(`${url}/${formation.id}/demandes-modification`, { saisie, motif })
    else if (formation) await api.put(`${url}/${formation.id}?version=${formation.version}`, saisie)
    else await api.post(url, saisie)
    onFait(demande)
  }

  return (
    <FormulaireRubrique
      titre={
        formation
          ? demande
            ? 'Demander une modification de la formation'
            : 'Modifier la formation'
          : 'Ajouter une formation'
      }
      libelle={formation ? 'Enregistrer' : 'Ajouter'}
      demande={demande}
      onFermer={onFermer}
      envoyer={envoyer}
    >
      <Intro icone="diplome" teinte="ambre">
        Formation suivie pendant la carrière. La copie du certificat se range dans les pièces, nature « Formation ».
      </Intro>
      <label>
        <span>
          Intitulé <Requis />
        </span>
        <input
          required
          maxLength={200}
          value={intitule}
          placeholder="Ex. : Contrôle des compagnies d'assurances"
          onChange={(e) => setIntitule(e.target.value)}
        />
      </label>
      <label>
        Organisme de formation
        <input maxLength={200} value={organisme} onChange={(e) => setOrganisme(e.target.value)} />
      </label>
      <label>
        Lieu
        <input maxLength={150} value={lieu} placeholder="Ville, pays ou en ligne" onChange={(e) => setLieu(e.target.value)} />
      </label>
      <label>
        <span>
          Début <Requis />
        </span>
        <input type="date" required value={dateDebut} onChange={(e) => setDateDebut(e.target.value)} />
      </label>
      <label>
        <span>Fin {certificatObtenu && <Requis />}</span>
        <input
          type="date"
          required={certificatObtenu}
          min={dateDebut || undefined}
          max={certificatObtenu ? aujourdhuiIso() : undefined}
          value={dateFin}
          onChange={(e) => setDateFin(e.target.value)}
        />
      </label>
      <label className="case">
        <input type="checkbox" checked={certificatObtenu} onChange={(e) => setCertificatObtenu(e.target.checked)} />
        Certificat obtenu
      </label>
      {certificatObtenu && (
        <label>
          Intitulé ou numéro du certificat
          <input maxLength={200} value={certificat} onChange={(e) => setCertificat(e.target.value)} />
        </label>
      )}
      <label>
        Observations
        <input maxLength={500} value={observations} onChange={(e) => setObservations(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}
