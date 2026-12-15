import type { ReactNode } from 'react'

/** Astérisque d'un champ obligatoire (le navigateur le contrôle aussi avec `required`). */
export function Requis() {
  return (
    // L'astérisque vient de la feuille de style : le libellé du champ reste « Nom », pas « Nom* ».
    <span className="marque-requis" aria-hidden="true" />
  )
}

/** Rappel en tête de formulaire : ce que signifie l'astérisque. */
export function NoteRequis() {
  return (
    <p className="aide pleine-largeur note-requis">
      Les champs marqués d'un astérisque <span className="marque-requis-texte">*</span> sont obligatoires.
    </p>
  )
}

/**
 * Section d'un formulaire : un titre, une courte explication facultative, puis les champs rangés
 * en colonnes (une seule sur téléphone).
 */
export function Section({
  titre,
  description,
  children,
  colonnes = true,
}: {
  titre: string
  description?: ReactNode
  children: ReactNode
  /** false : les champs s'empilent sur toute la largeur. */
  colonnes?: boolean
}) {
  return (
    <fieldset className="section-formulaire">
      <legend>{titre}</legend>
      {description && <p className="aide section-description">{description}</p>}
      <div className={colonnes ? 'champs-colonnes' : 'champs-pile'}>{children}</div>
    </fieldset>
  )
}
