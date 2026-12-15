import type { ReactNode } from 'react'
import type { Teinte } from './Fiche.tsx'
import Icone, { type NomIcone } from './Icone.tsx'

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
  icone,
  teinte = 'bleu',
}: {
  titre: string
  description?: ReactNode
  children: ReactNode
  /** false : les champs s'empilent sur toute la largeur. */
  colonnes?: boolean
  /** Icône de la rubrique, dans une vignette de sa couleur. */
  icone?: NomIcone
  /** Couleur de la rubrique (la même que sur la fiche en lecture). */
  teinte?: Teinte
}) {
  return (
    <fieldset className={`section-formulaire teinte-${teinte}`}>
      <legend>
        {icone && (
          <span className="vignette vignette-petite" aria-hidden="true">
            <Icone nom={icone} taille={16} />
          </span>
        )}
        {titre}
      </legend>
      {description && <p className="aide section-description">{description}</p>}
      <div className={colonnes ? 'champs-colonnes' : 'champs-pile'}>{children}</div>
    </fieldset>
  )
}

/**
 * Bandeau d'introduction d'un formulaire court (dialogue) : la vignette de la rubrique et une
 * phrase qui dit ce que le formulaire va faire.
 */
export function Intro({
  icone,
  teinte = 'bleu',
  titre,
  children,
}: {
  icone: NomIcone
  teinte?: Teinte
  titre?: ReactNode
  children?: ReactNode
}) {
  return (
    <div className={`intro-formulaire teinte-${teinte}`}>
      <span className="vignette" aria-hidden="true">
        <Icone nom={icone} />
      </span>
      <div>
        {titre && <strong>{titre}</strong>}
        {children && <div className="intro-texte">{children}</div>}
      </div>
    </div>
  )
}
