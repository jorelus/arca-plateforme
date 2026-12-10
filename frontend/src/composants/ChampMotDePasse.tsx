import { useState, type InputHTMLAttributes } from 'react'

type Proprietes = Omit<InputHTMLAttributes<HTMLInputElement>, 'type'>

/**
 * Champ de mot de passe avec un bouton « œil » pour afficher la saisie en clair.
 * À placer dans un <label> : le libellé reste attaché au champ.
 */
export function ChampMotDePasse(props: Proprietes) {
  const [visible, setVisible] = useState(false)
  return (
    <span className="champ-mot-de-passe">
      <input {...props} type={visible ? 'text' : 'password'} />
      <button
        type="button"
        className="bouton-oeil"
        aria-label={visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe'}
        aria-pressed={visible}
        title={visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe'}
        onClick={() => setVisible((v) => !v)}
      >
        <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12z" />
          <circle cx="12" cy="12" r="3" />
          {visible && <line x1="3" y1="3" x2="21" y2="21" />}
        </svg>
      </button>
    </span>
  )
}
