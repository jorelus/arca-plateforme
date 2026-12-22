import {
  LIBELLES_REPONDANT,
  LIBELLES_TYPE,
  ORDRE_RUBRIQUES,
  RUBRIQUES,
  type Repondant,
  type Rubrique,
  type SaisieQuestion,
  type TypeQuestion,
} from './types.ts'

/** Champs d'une question : dans un questionnaire de la DRH ou ajoutée par un supérieur. */
export default function ChampsQuestion({
  question: q,
  onChange,
  repondants = ['AGENT', 'SUPERIEUR', 'LES_DEUX'],
}: {
  question: SaisieQuestion
  onChange: (q: SaisieQuestion) => void
  repondants?: Repondant[]
}) {
  return (
    <div className="champs-colonnes">
      <label className="pleine-largeur">
        Question
        <textarea
          rows={2}
          maxLength={500}
          required
          value={q.libelle}
          onChange={(e) => onChange({ ...q, libelle: e.target.value })}
        />
      </label>
      <label>
        Rubrique
        <select value={q.rubrique} onChange={(e) => onChange({ ...q, rubrique: e.target.value as Rubrique })}>
          {ORDRE_RUBRIQUES.map((r) => (
            <option key={r} value={r}>
              {RUBRIQUES[r].libelle}
            </option>
          ))}
        </select>
      </label>
      <label>
        Réponse
        <select value={q.type} onChange={(e) => onChange({ ...q, type: e.target.value as TypeQuestion })}>
          {(Object.keys(LIBELLES_TYPE) as TypeQuestion[]).map((t) => (
            <option key={t} value={t}>
              {LIBELLES_TYPE[t]}
            </option>
          ))}
        </select>
      </label>
      <label>
        Qui répond
        <select value={q.repondant} onChange={(e) => onChange({ ...q, repondant: e.target.value as Repondant })}>
          {repondants.map((r) => (
            <option key={r} value={r}>
              {LIBELLES_REPONDANT[r]}
            </option>
          ))}
        </select>
      </label>
      <label className="case">
        <input
          type="checkbox"
          checked={q.obligatoire}
          onChange={(e) => onChange({ ...q, obligatoire: e.target.checked })}
        />
        Réponse obligatoire
      </label>
    </div>
  )
}
