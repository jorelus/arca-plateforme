import { useState, type ReactNode } from 'react'

/**
 * Fenêtre de dialogue. Chaque formulaire peut être agrandi en plein écran (champs sur deux
 * colonnes) ou réduit en barre (la saisie est conservée) afin de consulter la page derrière.
 * Les longs formulaires passent `grande` : fenêtre plus large, champs sur deux colonnes dès
 * l'ouverture. Les courtes confirmations passent `agrandissable={false}` : ni agrandir ni réduire.
 */
export default function Dialogue({
  titre,
  children,
  onFermer,
  grande = false,
  agrandissable = true,
}: {
  titre: string
  children: ReactNode
  onFermer: () => void
  grande?: boolean
  agrandissable?: boolean
}) {
  const [etat, setEtat] = useState<'normale' | 'plein-ecran' | 'reduite'>('normale')
  const reduite = etat === 'reduite'
  const classes = ['dialogue', 'dialogue-large', grande && 'dialogue-grande', etat === 'plein-ecran' && 'dialogue-plein-ecran']
    .filter(Boolean)
    .join(' ')
  return (
    <div
      className={reduite ? 'voile-reduit' : 'voile'}
      role="dialog"
      aria-modal={reduite ? undefined : true}
      aria-label={titre}
    >
      <div className={reduite ? 'dialogue dialogue-barre' : classes}>
        <div className="dialogue-entete">
          <h2>{titre}</h2>
          <div className="dialogue-boutons">
            {(grande || agrandissable) && (
              <>
                <button
                  type="button"
                  className="bouton-icone"
                  onClick={() => setEtat(reduite ? 'normale' : 'reduite')}
                  aria-label={reduite ? 'Rouvrir' : 'Réduire'}
                  title={reduite ? 'Rouvrir' : 'Réduire'}
                >
                  {reduite ? '▴' : '–'}
                </button>
                {!reduite && (
                  <button
                    type="button"
                    className="bouton-icone"
                    onClick={() => setEtat(etat === 'plein-ecran' ? 'normale' : 'plein-ecran')}
                    aria-label={etat === 'plein-ecran' ? 'Rétablir la taille' : 'Agrandir'}
                    title={etat === 'plein-ecran' ? 'Rétablir la taille' : 'Agrandir'}
                  >
                    {etat === 'plein-ecran' ? '❐' : '□'}
                  </button>
                )}
              </>
            )}
            <button type="button" className="fermer" onClick={onFermer} aria-label="Fermer">
              ×
            </button>
          </div>
        </div>
        <div hidden={reduite}>{children}</div>
      </div>
    </div>
  )
}
