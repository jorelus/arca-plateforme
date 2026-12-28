import type { TypeDirection } from '../administration/types.ts'
import Photo from '../composants/Photo.tsx'
import { useDonnees } from '../composants/outils.ts'

export interface ResponsableVue {
  id: number
  prenom: string
  nom: string
  fonction: string | null
  photoVersion: number | null
}

export interface EntiteVue {
  id: number
  code: string
  libelle: string
  sigle: string | null
  type: TypeDirection
  parentId: number | null
  titreResponsable: string
  responsable: ResponsableVue | null
  /** Le directeur général adjoint, à la Direction générale seulement. */
  titreAdjoint?: string | null
  adjoint?: ResponsableVue | null
}

/** Niveaux dessinés en arbre ; en dessous (services, sections), les entités s'empilent sous leur direction. */
const EN_ARBRE: TypeDirection[] = ['CONSEIL_ADMINISTRATION', 'DIRECTION_GENERALE', 'DIRECTION', 'UNITE', 'CELLULE']

/**
 * Organigramme de l'ARCA (D-56), ouvert à tous les agents : le Conseil d'administration, la Direction
 * générale, les directions et unités, puis leurs services et sections, avec le nom et la photo de
 * chaque responsable.
 */
export default function PageOrganigrammeArca() {
  const { donnees, erreur } = useDonnees<EntiteVue[]>('/api/organigramme')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p>Chargement…</p>

  const enfants = new Map<number | null, EntiteVue[]>()
  for (const e of donnees) {
    const liste = enfants.get(e.parentId) ?? []
    liste.push(e)
    enfants.set(e.parentId, liste)
  }
  const ids = new Set(donnees.map((e) => e.id))
  const sousEntites = (id: number) =>
    (enfants.get(id) ?? []).sort((a, b) => a.libelle.localeCompare(b.libelle, 'fr'))
  const racines = donnees.filter((e) => e.parentId === null || !ids.has(e.parentId))

  // Une entité et ce qui en dépend : directions, unités et cellules en arbre, services et sections empilés dessous.
  const branche = (e: EntiteVue) => {
    const dessous = sousEntites(e.id)
    const enArbre = dessous.filter((d) => EN_ARBRE.includes(d.type))
    const empilees = dessous.filter((d) => !EN_ARBRE.includes(d.type))
    return (
      <li key={e.id}>
        <Carte entite={e} />
        {empilees.length > 0 && (
          <ul className="org-pile" aria-label={`Rattachés à ${e.libelle}`}>
            {empilees.map((s) => pile(s))}
          </ul>
        )}
        {enArbre.length > 0 && <ul>{enArbre.map(branche)}</ul>}
      </li>
    )
  }

  // Entités empilées sous leur entité de rattachement.
  const pile = (e: EntiteVue) => {
    const dessous = sousEntites(e.id)
    return (
      <li key={e.id}>
        <Carte entite={e} compacte />
        {dessous.length > 0 && <ul className="org-pile">{dessous.map(pile)}</ul>}
      </li>
    )
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Organigramme de l'ARCA</h1>
        <button className="secondaire" onClick={() => window.print()}>
          Imprimer
        </button>
      </div>
      <div className="org-defilement">
        <ul className="org-arbre">{racines.map(branche)}</ul>
      </div>
    </section>
  )
}

/** Carte d'une entité, avec la photo et le nom de son responsable. */
function Carte({ entite: e, compacte }: { entite: EntiteVue; compacte?: boolean }) {
  const r = e.responsable
  const conseil = e.type === 'CONSEIL_ADMINISTRATION'
  return (
    <div className={`org-carte org-${e.type.toLowerCase()}${compacte ? ' org-compacte' : ''}`}>
      {r && <Photo id={r.id} prenom={r.prenom} nom={r.nom} version={r.photoVersion} taille={compacte ? 36 : 56} />}
      <div className="org-texte">
        <span className="org-entite">
          {e.libelle}
          {e.sigle && e.sigle !== e.libelle && <span className="discret"> ({e.sigle})</span>}
        </span>
        {r && (
          <>
            <span className="org-nom">
              {r.prenom} {r.nom}
            </span>
            <span className="discret">{e.titreResponsable}</span>
          </>
        )}
        {!r && !conseil && <span className="discret">{e.titreResponsable} : non désigné</span>}
        {conseil && <span className="discret">La Direction générale lui rend compte</span>}
        {e.adjoint && (
          <span className="org-adjoint">
            <Photo id={e.adjoint.id} prenom={e.adjoint.prenom} nom={e.adjoint.nom} version={e.adjoint.photoVersion} taille={32} />
            <span>
              <span className="org-nom">
                {e.adjoint.prenom} {e.adjoint.nom}
              </span>{' '}
              <span className="discret">{e.titreAdjoint}</span>
            </span>
          </span>
        )}
      </div>
    </div>
  )
}
