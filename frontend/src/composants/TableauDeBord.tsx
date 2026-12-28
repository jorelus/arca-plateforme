import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

/** Éléments communs des accueils (tableaux de bord) des modules. */

export interface LigneTdb {
  nom: string
  detail: string | null
}
export interface ListeTdb<L extends LigneTdb = LigneTdb> {
  total: number
  lignes: L[]
}
export interface Repartition {
  cle: string
  libelle: string | null
  nombre: number
}

/** Un chiffre clé du tableau de bord, cliquable si un lien est donné. */
export function Chiffre({
  valeur,
  libelle,
  lien,
  alerte,
}: {
  valeur: number
  libelle: string
  lien?: string
  /** Mis en évidence quand la valeur n'est pas nulle (quelque chose à traiter). */
  alerte?: boolean
}) {
  const classe = `tdb-chiffre${alerte && valeur > 0 ? ' tdb-chiffre-alerte' : ''}`
  const contenu = (
    <>
      <span className="tdb-valeur">{valeur}</span>
      <span className="tdb-libelle">{libelle}</span>
    </>
  )
  return lien ? (
    <Link className={classe} to={lien}>
      {contenu}
    </Link>
  ) : (
    <div className={classe}>{contenu}</div>
  )
}

/** Répartition en barres horizontales ; la plus longue correspond au plus grand nombre. */
export function Barres({
  titre,
  lignes,
  total,
  vide = 'Aucun agent.',
}: {
  titre: string
  lignes: Repartition[]
  total: number
  vide?: string
}) {
  const max = Math.max(1, ...lignes.map((l) => l.nombre))
  return (
    <section className="tdb-bloc">
      <h2>{titre}</h2>
      {lignes.length === 0 ? (
        <p className="discret">{vide}</p>
      ) : (
        <table className="tdb-barres">
          <tbody>
            {lignes.map((l) => (
              <tr key={l.cle} title={`${l.libelle} : ${l.nombre} sur ${total}`}>
                <th scope="row">{l.libelle}</th>
                <td>
                  <span className="tdb-barre" style={{ width: `${(l.nombre / max) * 100}%` }} />
                </td>
                <td className="nombre">{l.nombre}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}

/** Liste courte (le total est donné à part) ; {@code lien} mène à la fiche de chaque ligne. */
export function Bloc<L extends LigneTdb>({
  titre,
  liste,
  vide,
  lien,
  pied,
}: {
  titre: string
  liste: ListeTdb<L>
  vide: string
  lien?: (ligne: L) => string | null
  pied?: ReactNode
}) {
  return (
    <section className="tdb-bloc">
      <h2>
        {titre} {liste.total > 0 && <span className="discret">({liste.total})</span>}
      </h2>
      {liste.total === 0 ? (
        <p className="discret">{vide}</p>
      ) : (
        <ul className="tdb-liste">
          {liste.lignes.map((l, i) => {
            const cible = lien?.(l)
            return (
              <li key={i}>
                {cible ? <Link to={cible}>{l.nom}</Link> : l.nom}
                {l.detail && <span className="discret"> – {l.detail}</span>}
              </li>
            )
          })}
          {liste.total > liste.lignes.length && (
            <li className="discret">et {liste.total - liste.lignes.length} autre(s)</li>
          )}
        </ul>
      )}
      {pied}
    </section>
  )
}
