import { LIBELLES_STATUT, mention, noteFr, type StatutEvaluation } from './types.ts'

export function PastilleStatut({ statut }: { statut: StatutEvaluation }) {
  return <span className={`pastille pastille-eval-${statut.toLowerCase()}`}>{LIBELLES_STATUT[statut]}</span>
}

/** Note sur 5 avec sa mention, ou un tiret si elle n'est pas encore donnée. */
export function Note({ note }: { note: number | null }) {
  if (note === null) return <span className="discret">—</span>
  return (
    <>
      <strong>{noteFr(note)}</strong> / 5 <span className="discret">{mention(note)}</span>
    </>
  )
}
