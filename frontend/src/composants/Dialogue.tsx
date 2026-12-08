import type { ReactNode } from 'react'

export default function Dialogue({
  titre,
  children,
  onFermer,
}: {
  titre: string
  children: ReactNode
  onFermer: () => void
}) {
  return (
    <div className="voile" role="dialog" aria-modal="true" aria-label={titre}>
      <div className="dialogue dialogue-large">
        <div className="dialogue-entete">
          <h2>{titre}</h2>
          <button className="fermer" onClick={onFermer} aria-label="Fermer">
            ×
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}
