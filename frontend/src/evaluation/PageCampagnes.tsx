import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { LIBELLES_STATUT_EMPLOI, type StatutEmploi } from '../rh/types.ts'
import { ACCES_EVALUATION } from './acces.ts'
import { LIBELLES_CAMPAGNE, type Campagne, type Questionnaire } from './types.ts'

/** Campagnes annuelles d'évaluation (DRH). */
export default function PageCampagnes() {
  const { aPermission } = useAuth()
  const gerer = ACCES_EVALUATION.gerer.some(aPermission)
  const { donnees, erreur, recharger } = useDonnees<Campagne[]>('/api/evaluations/campagnes')
  const [creation, setCreation] = useState(false)
  return (
    <section>
      <div className="titre-page">
        <h1>Campagnes d'évaluation</h1>
        {gerer && <button onClick={() => setCreation(true)}>Nouvelle campagne</button>}
      </div>
      <p className="aide">
        À l'ouverture d'une campagne, SIGA crée l'évaluation de chaque agent concerné et désigne son supérieur immédiat
        d'après l'organigramme. Un agent n'est évalué qu'une fois par exercice.
      </p>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune campagne</strong>
          <span className="discret">Relisez d'abord le questionnaire de départ, puis créez la campagne de l'exercice.</span>
        </div>
      )}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Campagne</th>
              <th>Exercice</th>
              <th>État</th>
              <th>Réponses des agents</th>
              <th>Fin</th>
            </tr>
          </thead>
          <tbody>
            {donnees.map((c) => (
              <tr key={c.id}>
                <td>
                  <Link to={`/evaluations/campagnes/${c.id}`}>{c.libelle}</Link>
                </td>
                <td>{c.libelleExercice}</td>
                <td>
                  <span className={`pastille pastille-campagne-${c.statut.toLowerCase()}`}>{LIBELLES_CAMPAGNE[c.statut]}</span>
                </td>
                <td>jusqu'au {dateFr(c.dateLimiteAgent)}</td>
                <td>{dateFr(c.dateFin)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {creation && (
        <DialogueCampagne
          campagne={null}
          onFermer={() => setCreation(false)}
          onFait={() => {
            setCreation(false)
            recharger()
          }}
        />
      )}
    </section>
  )
}

const STATUTS = Object.keys(LIBELLES_STATUT_EMPLOI) as StatutEmploi[]

/** Création ou modification d'une campagne d'évaluation. */
export function DialogueCampagne({
  campagne: c,
  onFermer,
  onFait,
}: {
  campagne: Campagne | null
  onFermer: () => void
  onFait: () => void
}) {
  // Exercice fiscal : du 1er octobre au 30 septembre (le serveur contrôle).
  const [annee, mois] = aujourdhuiIso().split('-').map(Number)
  const courant = mois >= 10 ? annee : annee - 1
  const { donnees: questionnaires } = useDonnees<Questionnaire[]>('/api/evaluations/questionnaires')
  const actifs = questionnaires?.filter((q) => q.actif || q.id === c?.questionnaireId) ?? []
  const [libelle, setLibelle] = useState(c?.libelle ?? '')
  const [exercice, setExercice] = useState(c?.exercice ?? courant)
  const [questionnaireId, setQuestionnaireId] = useState<number | null>(c?.questionnaireId ?? null)
  const [limite, setLimite] = useState(c?.dateLimiteAgent ?? '')
  const [fin, setFin] = useState(c?.dateFin ?? '')
  const [statuts, setStatuts] = useState<StatutEmploi[]>(c?.statutsEmploi ?? ['FONCTIONNAIRE', 'CONTRACTUEL'])
  const ouverte = c?.statut === 'OUVERTE'
  const choisi = questionnaireId ?? (actifs.length === 1 ? actifs[0].id : null)
  const exercices = [...new Set([courant, courant - 1, exercice])].sort((a, b) => b - a)
  return (
    <FormulaireDialogue
      titre={c ? 'Modifier la campagne' : 'Nouvelle campagne'}
      icone="calendrier"
      teinte="bleu"
      intro={
        ouverte
          ? 'La campagne est ouverte : seuls son libellé et ses échéances peuvent encore changer.'
          : "La campagne reste un brouillon tant que vous ne l'ouvrez pas ; personne n'est prévenu avant."
      }
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          libelle: libelle.trim(),
          exercice,
          questionnaireId: choisi,
          dateLimiteAgent: limite,
          dateFin: fin,
          statutsEmploi: statuts,
          version: c?.version ?? null,
        }
        if (c) await api.put(`/api/evaluations/campagnes/${c.id}`, corps)
        else await api.post('/api/evaluations/campagnes', corps)
        onFait()
      }}
    >
      <label>
        Libellé
        <input
          value={libelle}
          maxLength={150}
          required
          placeholder={`Évaluation annuelle ${exercice}-${exercice + 1}`}
          onChange={(e) => setLibelle(e.target.value)}
        />
      </label>
      <label>
        Exercice évalué
        <select value={exercice} disabled={ouverte} onChange={(e) => setExercice(Number(e.target.value))}>
          {exercices.map((x) => (
            <option key={x} value={x}>
              {x}-{x + 1}
            </option>
          ))}
        </select>
      </label>
      <label>
        Questionnaire
        <select
          value={choisi ?? ''}
          disabled={ouverte}
          required
          onChange={(e) => setQuestionnaireId(e.target.value === '' ? null : Number(e.target.value))}
        >
          <option value="">— Choisir —</option>
          {actifs.map((q) => (
            <option key={q.id} value={q.id}>
              {q.intitule}
            </option>
          ))}
        </select>
      </label>
      <div className="grille-2">
        <label>
          Réponses des agents avant le
          <input type="date" value={limite} required onChange={(e) => setLimite(e.target.value)} />
        </label>
        <label>
          Fin de la campagne
          <input type="date" value={fin} min={limite || undefined} required onChange={(e) => setFin(e.target.value)} />
        </label>
      </div>
      <fieldset disabled={ouverte}>
        <legend>Agents évalués</legend>
        {STATUTS.map((s) => (
          <label key={s} className="case">
            <input
              type="checkbox"
              checked={statuts.includes(s)}
              onChange={(e) => setStatuts((l) => (e.target.checked ? [...l, s] : l.filter((x) => x !== s)))}
            />
            {LIBELLES_STATUT_EMPLOI[s]}
          </label>
        ))}
      </fieldset>
    </FormulaireDialogue>
  )
}
