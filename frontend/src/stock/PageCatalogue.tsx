import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import type { ArticleVue, CategorieVue, PageVue } from './types.ts'

/** Catalogue des articles (STK-01) et reprise du catalogue par fichier (STK-06). */
export default function PageCatalogue() {
  const { aPermission } = useAuth()
  const peutGerer = aPermission('STOCK_ARTICLE_GERER')
  const [texte, setTexte] = useState('')
  const [categorieId, setCategorieId] = useState('')
  const [page, setPage] = useState(0)
  const [edition, setEdition] = useState<ArticleVue | 'nouveau' | null>(null)
  const [import_, setImport] = useState(false)
  const [gestionCategories, setGestionCategories] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const requete = new URLSearchParams({ page: String(page), taille: '50' })
  if (texte.trim()) requete.set('q', texte.trim())
  if (categorieId) requete.set('categorieId', categorieId)
  if (!peutGerer) requete.set('actif', 'true')
  const { donnees, erreur, recharger } = useDonnees<PageVue<ArticleVue>>(`/api/stock/articles?${requete}`)
  const { donnees: categories, recharger: rechargerCategories } = useDonnees<CategorieVue[]>('/api/stock/categories')

  return (
    <section>
      <div className="titre-page">
        <h1>Catalogue des articles</h1>
        {peutGerer && (
          <span className="actions-ligne">
            <button className="secondaire" onClick={() => setGestionCategories(true)}>Catégories</button>
            <button className="secondaire" onClick={() => setImport(true)}>Importer un fichier</button>
            <button onClick={() => setEdition('nouveau')}>Nouvel article</button>
          </span>
        )}
      </div>
      {message && <p className="alerte alerte-info" role="status">{message}</p>}
      <div className="filtres">
        <label>
          Recherche
          <input value={texte} onChange={(e) => { setTexte(e.target.value); setPage(0) }} placeholder="Code ou libellé" />
        </label>
        <label>
          Catégorie
          <select value={categorieId} onChange={(e) => { setCategorieId(e.target.value); setPage(0) }}>
            <option value="">Toutes</option>
            {categories?.map((c) => (
              <option key={c.id} value={c.id}>{c.libelle}</option>
            ))}
          </select>
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Code</th>
              <th>Article</th>
              <th>Catégorie</th>
              <th>Unité</th>
              <th>Seuil d'alerte</th>
              {peutGerer && <th />}
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((a) => (
              <tr key={a.id} className={a.actif ? '' : 'retiree'}>
                <td>{a.code}</td>
                <td>
                  {a.libelle}
                  {a.consigne && <span className="pastille"> consigné</span>}
                  {a.description && <div className="discret">{a.description}</div>}
                </td>
                <td>{a.categorie.libelle}</td>
                <td>{a.unite}</td>
                <td>{a.seuilAlerte > 0 ? a.seuilAlerte : '—'}</td>
                {peutGerer && (
                  <td>
                    <button className="lien" onClick={() => setEdition(a)}>Modifier</button>
                  </td>
                )}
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
      {edition && categories && (
        <EditionArticle
          article={edition === 'nouveau' ? null : edition}
          categories={categories.filter((c) => c.actif)}
          onFermer={() => setEdition(null)}
          onEnregistre={() => {
            setEdition(null)
            recharger()
          }}
        />
      )}
      {gestionCategories && categories && (
        <GestionCategories
          categories={categories}
          onFermer={() => setGestionCategories(false)}
          onChange={() => {
            rechargerCategories()
            recharger()
          }}
        />
      )}
      {import_ && (
        <ImportFichier
          titre="Importer le catalogue"
          url="/api/stock/articles/import"
          aide={
            <>
              Fichier CSV en UTF-8, séparateur « ; » (Excel : « CSV UTF-8 »), une ligne par article :
              <br />
              <code>code;libellé;catégorie;unité;seuil;description</code>
              <br />
              La catégorie est donnée par son code ({categories?.map((c) => c.code).join(', ')}). Le seuil et la
              description sont facultatifs. Si une ligne est fausse, rien n'est enregistré.
            </>
          }
          onFermer={() => setImport(false)}
          onFait={(r: { crees: number }) => {
            setImport(false)
            setMessage(`${r.crees} article(s) ajouté(s) au catalogue.`)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Catégories du catalogue (STK-01) : création, libellé, retrait. Une catégorie ne se supprime pas (RG-06). */
function GestionCategories({
  categories,
  onFermer,
  onChange,
}: {
  categories: CategorieVue[]
  onFermer: () => void
  onChange: () => void
}) {
  const [edition, setEdition] = useState<CategorieVue | null>(null)
  const [code, setCode] = useState('')
  const [libelle, setLibelle] = useState('')
  const [actif, setActif] = useState(true)
  const [erreur, setErreur] = useState<string | null>(null)

  const choisir = (c: CategorieVue | null) => {
    setEdition(c)
    setCode(c?.code ?? '')
    setLibelle(c?.libelle ?? '')
    setActif(c?.actif ?? true)
    setErreur(null)
  }

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      if (edition) await api.put(`/api/stock/categories/${edition.id}`, { code, libelle, actif, version: edition.version })
      else await api.post('/api/stock/categories', { code, libelle })
      choisir(null)
      onChange()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Catégories d'articles" onFermer={onFermer}>
      <table className="tableau">
        <thead>
          <tr>
            <th>Code</th>
            <th>Libellé</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {categories.map((c) => (
            <tr key={c.id} className={c.actif ? '' : 'retiree'}>
              <td>{c.code}</td>
              <td>{c.libelle}{!c.actif && ' (retirée)'}</td>
              <td>
                <button className="lien" onClick={() => choisir(c)} aria-label={`Modifier la catégorie ${c.libelle}`}>
                  Modifier
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <form onSubmit={soumettre}>
        <h3>{edition ? `Modifier « ${edition.libelle} »` : 'Nouvelle catégorie'}</h3>
        <div className="grille-2">
          <label>
            Code de la catégorie
            <input value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} placeholder="CARBURANT" required />
          </label>
          <label>
            Libellé de la catégorie
            <input value={libelle} onChange={(e) => setLibelle(e.target.value)} required />
          </label>
        </div>
        {edition && (
          <label className="case">
            <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
            Catégorie proposée pour les nouveaux articles
          </label>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          {edition && <button type="button" className="secondaire" onClick={() => choisir(null)}>Annuler la modification</button>}
          <button type="submit">{edition ? 'Enregistrer' : 'Ajouter la catégorie'}</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Création ou modification d'un article. */
export function EditionArticle({
  article,
  categories,
  onFermer,
  onEnregistre,
}: {
  article: ArticleVue | null
  categories: CategorieVue[]
  onFermer: () => void
  onEnregistre: (article: ArticleVue) => void
}) {
  const [code, setCode] = useState(article?.code ?? '')
  const [libelle, setLibelle] = useState(article?.libelle ?? '')
  const [description, setDescription] = useState(article?.description ?? '')
  const [categorieId, setCategorieId] = useState(String(article?.categorie.id ?? categories[0]?.id ?? ''))
  const [unite, setUnite] = useState(article?.unite ?? '')
  const [seuil, setSeuil] = useState(String(article?.seuilAlerte ?? 0))
  const [actif, setActif] = useState(article?.actif ?? true)
  const [consigne, setConsigne] = useState(article?.consigne ?? false)
  const [montantConsigne, setMontantConsigne] = useState(
    article?.montantConsigne == null ? '' : String(article.montantConsigne),
  )
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    const corps = {
      code,
      libelle,
      description,
      categorieId: Number(categorieId),
      unite,
      seuilAlerte: Number(seuil || 0),
      actif,
      consigne,
      montantConsigne: consigne && montantConsigne !== '' ? Number(montantConsigne) : null,
      version: article?.version,
    }
    try {
      onEnregistre(
        article
          ? await api.put<ArticleVue>(`/api/stock/articles/${article.id}`, corps)
          : await api.post<ArticleVue>('/api/stock/articles', corps),
      )
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre={article ? `Modifier « ${article.libelle} »` : 'Nouvel article'} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <div className="grille-2">
          <label>
            Code
            <input value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} required />
          </label>
          <label>
            Catégorie
            <select value={categorieId} onChange={(e) => setCategorieId(e.target.value)} required>
              {categories.map((c) => (
                <option key={c.id} value={c.id}>{c.libelle}</option>
              ))}
            </select>
          </label>
        </div>
        <label>
          Libellé
          <input value={libelle} onChange={(e) => setLibelle(e.target.value)} required />
        </label>
        <label>
          Description
          <input value={description} onChange={(e) => setDescription(e.target.value)} />
        </label>
        <div className="grille-2">
          <label>
            Unité
            <input value={unite} onChange={(e) => setUnite(e.target.value)} placeholder="rame, boîte, unité…" required />
          </label>
          <label>
            Seuil d'alerte
            <input type="number" min={0} value={seuil} onChange={(e) => setSeuil(e.target.value)} />
          </label>
        </div>
        <p className="aide">Le gestionnaire est prévenu quand la quantité descend au seuil. 0 : pas d'alerte.</p>
        <label className="case">
          <input type="checkbox" checked={consigne} onChange={(e) => setConsigne(e.target.checked)} />
          Contenant consigné (gros gallon d'eau) : les vides sont à rendre au fournisseur
        </label>
        {consigne && (
          <label>
            Consigne par contenant (facultatif)
            <input
              type="number"
              min={0}
              step="0.01"
              value={montantConsigne}
              onChange={(e) => setMontantConsigne(e.target.value)}
            />
          </label>
        )}
        {article && (
          <label className="case">
            <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
            Article proposé aux demandeurs
          </label>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Envoi d'un fichier CSV de reprise, en tout ou rien. */
export function ImportFichier<T>({
  titre,
  url,
  aide,
  onFermer,
  onFait,
}: {
  titre: string
  url: string
  aide: React.ReactNode
  onFermer: () => void
  onFait: (resultat: T) => void
}) {
  const [fichier, setFichier] = useState<File | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    if (!fichier) return
    setErreur(null)
    setEnvoi(true)
    try {
      onFait(await api.televerser<T>(url, fichier))
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnvoi(false)
    }
  }
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <p className="aide">{aide}</p>
        <label>
          Fichier
          <input type="file" accept=".csv,text/csv" onChange={(e) => setFichier(e.target.files?.[0] ?? null)} required />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit" disabled={!fichier || envoi}>{envoi ? 'Envoi…' : 'Importer'}</button>
        </div>
      </form>
    </Dialogue>
  )
}
