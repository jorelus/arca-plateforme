import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { dateHeureFr, useDonnees } from '../composants/outils.ts'
import MagasinCourant from './MagasinCourant.tsx'
import { LIBELLES_MOUVEMENT, type MagasinVue, type MouvementVue, type PageVue, type TypeMouvement } from './types.ts'

/** Historique des mouvements d'un magasin : entrées, sorties, ajustements, reprise. */
export default function PageMouvements() {
  return <MagasinCourant>{(m) => <Mouvements magasin={m} />}</MagasinCourant>
}

/** Mouvements du magasin, filtrés par article, type et dates. */
function Mouvements({ magasin }: { magasin: MagasinVue }) {
  const [params] = useSearchParams()
  const [type, setType] = useState<TypeMouvement | ''>('')
  const [du, setDu] = useState('')
  const [au, setAu] = useState('')
  const [page, setPage] = useState(0)
  const requete = new URLSearchParams({ page: String(page), taille: '50' })
  const article = params.get('article')
  if (article) requete.set('articleId', article)
  if (type) requete.set('type', type)
  if (du) requete.set('du', du)
  if (au) requete.set('au', au)
  const { donnees, erreur } = useDonnees<PageVue<MouvementVue>>(`/api/stock/magasins/${magasin.id}/mouvements?${requete}`)

  return (
    <section>
      <p>
        <Link to={`/stock/etat?magasin=${magasin.id}`}>← État du stock</Link>
      </p>
      <h1>Mouvements — {magasin.libelle}</h1>
      <div className="filtres">
        <label>
          Nature
          <select value={type} onChange={(e) => { setType(e.target.value as TypeMouvement | ''); setPage(0) }}>
            <option value="">Toutes</option>
            {Object.entries(LIBELLES_MOUVEMENT).map(([v, l]) => (
              <option key={v} value={v}>{l}</option>
            ))}
          </select>
        </label>
        <label>
          Du
          <input type="date" value={du} onChange={(e) => { setDu(e.target.value); setPage(0) }} />
        </label>
        <label>
          Au
          <input type="date" value={au} onChange={(e) => { setAu(e.target.value); setPage(0) }} />
        </label>
        {article && <Link to={`/stock/mouvements?magasin=${magasin.id}`}>Tous les articles</Link>}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Nature</th>
              <th>Article</th>
              <th>Quantité</th>
              <th>Stock après</th>
              <th>Détail</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((m) => (
              <tr key={m.id}>
                <td>{dateHeureFr(m.date)}</td>
                <td>{LIBELLES_MOUVEMENT[m.type]}</td>
                <td>{m.articleLibelle} <span className="discret">{m.articleCode}</span></td>
                <td>{m.quantite > 0 ? `+${m.quantite}` : m.quantite} {m.unite}</td>
                <td>{m.quantiteApres}</td>
                <td className="discret">
                  {m.motif}
                  {m.prixUnitaire != null && ` · ${m.prixUnitaire} HTG l'unité`}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => setPage(page - 1)}>Précédente</button>
          <span>Page {page + 1} sur {donnees.pages}</span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => setPage(page + 1)}>Suivante</button>
        </div>
      )}
    </section>
  )
}
