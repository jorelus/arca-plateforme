import type { ReactNode } from 'react'
import Icone, { type NomIcone } from './Icone.tsx'

/**
 * Teinte d'une rubrique. La couleur, l'icône et le titre distinguent chaque rubrique d'un coup
 * d'œil, sur les fiches comme dans les formulaires (classes `.teinte-*` de la feuille de style).
 */
export type Teinte = 'bleu' | 'vert' | 'violet' | 'ambre' | 'sarcelle' | 'brique'

/** Pastille de couleur portant l'icône d'une rubrique. */
export function Vignette({ icone, taille = 20 }: { icone: NomIcone; taille?: number }) {
  return (
    <span className="vignette">
      <Icone nom={icone} taille={taille} />
    </span>
  )
}

/** Valeur d'une rubrique, ou « Non renseigné » en gris. */
export function Valeur({ children }: { children: ReactNode }) {
  const vide = children === null || children === undefined || children === '' || children === false
  return vide ? <span className="non-renseigne">Non renseigné</span> : <>{children}</>
}

/** Une ligne « libellé : valeur » d'une carte de fiche. */
export function Ligne({ libelle, children }: { libelle: string; children: ReactNode }) {
  return (
    <>
      <dt>{libelle}</dt>
      <dd>
        <Valeur>{children}</Valeur>
      </dd>
    </>
  )
}

/**
 * Carte d'une fiche en lecture : bandeau teinté avec vignette et titre, puis les lignes
 * (`Ligne`) ou un contenu libre (`libre`).
 */
export function CarteFiche({
  titre,
  icone,
  teinte,
  sousTitre,
  actions,
  libre = false,
  className = '',
  children,
}: {
  titre: string
  icone: NomIcone
  teinte: Teinte
  sousTitre?: ReactNode
  actions?: ReactNode
  /** true : le contenu n'est pas une liste de lignes (tableau, texte…). */
  libre?: boolean
  className?: string
  children: ReactNode
}) {
  return (
    <section className={`carte-fiche teinte-${teinte} ${className}`.trim()}>
      <header>
        <Vignette icone={icone} />
        <div className="carte-fiche-titre">
          <h3>{titre}</h3>
          {sousTitre && <span className="discret petit">{sousTitre}</span>}
        </div>
        {actions && <div className="carte-fiche-actions">{actions}</div>}
      </header>
      {libre ? <div className="carte-fiche-libre">{children}</div> : <dl>{children}</dl>}
    </section>
  )
}

/** Tuile d'un chiffre clé (en-tête d'une fiche). */
export function Tuile({
  libelle,
  icone,
  teinte,
  children,
}: {
  libelle: string
  icone: NomIcone
  teinte: Teinte
  children: ReactNode
}) {
  return (
    <div className={`tuile teinte-${teinte}`}>
      <Vignette icone={icone} />
      <dt>{libelle}</dt>
      <dd>{children}</dd>
    </div>
  )
}

/**
 * En-tête d'une fiche (bien, demande…) : bandeau de la couleur du module avec une grande vignette,
 * le titre de la page (h1), puis les actions et les tuiles des chiffres clés.
 */
export function EnteteFiche({
  icone,
  teinte,
  surtitre,
  titre,
  sousTitre,
  pastilles,
  annexe,
  actions,
  tuiles,
}: {
  icone: NomIcone
  teinte: Teinte
  surtitre?: ReactNode
  titre: ReactNode
  sousTitre?: ReactNode
  pastilles?: ReactNode
  /** Élément à droite du bandeau (code QR…). */
  annexe?: ReactNode
  actions?: ReactNode
  /** Tuiles (`Tuile`) des chiffres clés. */
  tuiles?: ReactNode
}) {
  return (
    <header className={`entete-fiche teinte-${teinte}`}>
      <div className="entete-fiche-bandeau">
        <Vignette icone={icone} taille={34} />
        <div className="entete-fiche-texte">
          {surtitre && <div className="entete-fiche-surtitre">{surtitre}</div>}
          <h1>{titre}</h1>
          {sousTitre && <p>{sousTitre}</p>}
          {pastilles && <div className="profil-pastilles entete-fiche-pastilles">{pastilles}</div>}
        </div>
        {annexe && <div className="entete-fiche-annexe">{annexe}</div>}
      </div>
      {actions && <div className="entete-fiche-actions">{actions}</div>}
      {tuiles && <dl className="profil-tuiles">{tuiles}</dl>}
    </header>
  )
}
