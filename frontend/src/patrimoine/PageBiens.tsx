import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import { ACCES_PATRIMOINE } from './acces.ts'
import FormulaireBien from './FormulaireBien.tsx'
import { LIBELLES_STATUT_BIEN, type Categorie, type PageBiens as Page, type StatutBien } from './types.ts'

/** Inventaire des biens (INF-01, INF-11) : recherche, création et choix des étiquettes à imprimer. */
export default function PageBiens() {
  const { aPermission } = useAuth()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const [saisie, setSaisie] = useState(params.get('q') ?? '')
  const [creation, setCreation] = useState(false)
  const [choisis, setChoisis] = useState<number[]>([])
  const gerer = ACCES_PATRIMOINE.gerer.some(aPermission)
  const q = params.get('q') ?? ''
  const categorieId = params.get('categorieId') ?? ''
  const statut = params.get('statut') ?? ''
  const page = Number(params.get('page') ?? 0)
  const { donnees: categories } = useDonnees<Categorie[]>('/api/patrimoine/categories')

  const requete = new URLSearchParams()
  if (q) requete.set('q', q)
  if (categorieId) requete.set('categorieId', categorieId)
  if (statut) requete.set('statut', statut)
  requete.set('page', String(page))
  const { donnees, erreur } = useDonnees<Page>(`/api/patrimoine/biens?${requete}`)

  const changer = (cle: string, valeur: string) => {
    const p = new URLSearchParams(params)
    if (valeur) p.set(cle, valeur)
    else p.delete(cle)
    p.delete('page')
    setParams(p)
  }
  // Coche ou décoche un bien de la sélection.
  const basculer = (id: number) => setChoisis((c) => (c.includes(id) ? c.filter((x) => x !== id) : [...c, id]))

  return (
    <section>
      <div className="titre-page">
        <h1>Biens</h1>
        {gerer && (
          <div className="barre-actions">
            <Link className="bouton secondaire" to="/patrimoine/import">
              Importer un inventaire
            </Link>
            <button onClick={() => setCreation(true)}>Nouveau bien</button>
          </div>
        )}
      </div>
      <form
        className="filtres"
        onSubmit={(e) => {
          e.preventDefault()
          changer('q', saisie.trim())
        }}
      >
        <label>
          Numéro, désignation ou n° de série
          <input type="search" value={saisie} onChange={(e) => setSaisie(e.target.value)} />
        </label>
        <label>
          Catégorie
          <select value={categorieId} onChange={(e) => changer('categorieId', e.target.value)}>
            <option value="">Toutes</option>
            {categories?.map((c) => (
              <option key={c.id} value={c.id}>
                {c.libelle}
              </option>
            ))}
          </select>
        </label>
        <label>
          État
          <select value={statut} onChange={(e) => changer('statut', e.target.value)}>
            <option value="">Tous</option>
            {(Object.keys(LIBELLES_STATUT_BIEN) as StatutBien[]).map((s) => (
              <option key={s} value={s}>
                {LIBELLES_STATUT_BIEN[s]}
              </option>
            ))}
          </select>
        </label>
        <button type="submit">Rechercher</button>
      </form>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {gerer && choisis.length > 0 && (
        <p className="alerte alerte-info">
          {choisis.length} bien{choisis.length > 1 ? 's' : ''} choisi{choisis.length > 1 ? 's' : ''}.{' '}
          <Link to={`/patrimoine/etiquettes?biens=${choisis.join(',')}`}>Imprimer les étiquettes</Link>
        </p>
      )}
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucun bien.</p>}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              {gerer && <th aria-label="Étiquette" />}
              <th>N° d'inventaire</th>
              <th>Désignation</th>
              <th>Catégorie</th>
              <th>Lieu</th>
              <th>Affecté à</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((b) => (
              <tr key={b.id}>
                {gerer && (
                  <td>
                    <input
                      type="checkbox"
                      aria-label={`Étiquette de ${b.numeroInventaire}`}
                      checked={choisis.includes(b.id)}
                      onChange={() => basculer(b.id)}
                    />
                  </td>
                )}
                <td>
                  <Link to={`/patrimoine/biens/${b.id}`}>{b.numeroInventaire}</Link>
                </td>
                <td>{b.libelle}</td>
                <td>{b.categorie}</td>
                <td>{b.lieu}</td>
                <td>{b.affecteA ?? <span className="discret">Non affecté</span>}</td>
                <td>{LIBELLES_STATUT_BIEN[b.statut]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => changerPage(page - 1)}>
            Précédente
          </button>
          <span>
            Page {page + 1} sur {donnees.pages}
          </span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => changerPage(page + 1)}>
            Suivante
          </button>
        </div>
      )}
      {creation && (
        <FormulaireBien onFermer={() => setCreation(false)} onEnregistre={(b) => navigate(`/patrimoine/biens/${b.id}`)} />
      )}
    </section>
  )

  function changerPage(n: number) {
    const p = new URLSearchParams(params)
    p.set('page', String(n))
    setParams(p)
  }
}
