import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { useEnvoiFactures } from '../composants/useEnvoiFactures.tsx'
import { aujourdhuiIso, messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixArticles, { type LigneSaisie } from './ChoixArticles.tsx'
import { EditionArticle } from './PageCatalogue.tsx'
import MagasinCourant from './MagasinCourant.tsx'
import type { CategorieVue, EntreeDetail, LigneEtatVue, MagasinVue } from './types.ts'

/** Quantités en stock et articles à réapprovisionner (STK-04) ; saisie des livraisons (STK-02). */
export default function PageEtatStock() {
  return <MagasinCourant>{(m) => <Etat magasin={m} />}</MagasinCourant>
}

/** Quantités en stock, avec recherche et filtre des articles sous le seuil d'alerte. */
function Etat({ magasin }: { magasin: MagasinVue }) {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const [texte, setTexte] = useState('')
  const [entree, setEntree] = useState(false)
  const sousSeuil = params.get('sousSeuil') === 'true'
  const requete = new URLSearchParams({ sousSeuil: String(sousSeuil) })
  if (texte.trim()) requete.set('q', texte.trim())
  const { donnees, erreur, recharger } = useDonnees<LigneEtatVue[]>(
    `/api/stock/magasins/${magasin.id}/etat?${requete}`,
  )

  return (
    <section>
      <div className="titre-page">
        <h1>État du stock — {magasin.libelle}</h1>
        {aPermission('STOCK_GERER') && <button onClick={() => setEntree(true)}>Enregistrer une livraison</button>}
      </div>
      <div className="filtres">
        <label>
          Recherche
          <input value={texte} onChange={(e) => setTexte(e.target.value)} placeholder="Code ou libellé" />
        </label>
        <label className="case">
          <input
            type="checkbox"
            checked={sousSeuil}
            onChange={(e) => {
              const p = new URLSearchParams(params)
              p.set('sousSeuil', String(e.target.checked))
              setParams(p)
            }}
          />
          À réapprovisionner seulement
        </label>
        <Link to={`/stock/livraisons?magasin=${magasin.id}`}>Livraisons et factures</Link>
        <Link to={`/stock/mouvements?magasin=${magasin.id}`}>Mouvements</Link>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucun article.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Catégorie</th>
              <th>Quantité</th>
              <th>Seuil d'alerte</th>
            </tr>
          </thead>
          <tbody>
            {donnees.map((l) => (
              <tr key={l.articleId} className={l.sousSeuil ? 'ligne-echec' : ''}>
                <td>
                  <Link to={`/stock/mouvements?magasin=${magasin.id}&article=${l.articleId}`}>{l.libelle}</Link>{' '}
                  <span className="discret">{l.code}</span>
                </td>
                <td>{l.categorie}</td>
                <td>
                  {l.quantite} {l.unite}
                  {l.sousSeuil && <span className="pastille pastille-sensible"> à réapprovisionner</span>}
                </td>
                <td>{l.seuilAlerte > 0 ? l.seuilAlerte : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {entree && (
        <NouvelleEntree
          magasin={magasin}
          onFermer={() => setEntree(false)}
          onFait={() => {
            setEntree(false)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Enregistrement d'une livraison ; un article absent du catalogue peut être créé sur place. */
function NouvelleEntree({ magasin, onFermer, onFait }: { magasin: MagasinVue; onFermer: () => void; onFait: () => void }) {
  const [fournisseur, setFournisseur] = useState('')
  const [bon, setBon] = useState('')
  const [date, setDate] = useState(aujourdhuiIso())
  const [observations, setObservations] = useState('')
  const [lignes, setLignes] = useState<LigneSaisie[]>([])
  const [erreur, setErreur] = useState<string | null>(null)
  const facture = useEnvoiFactures<EntreeDetail>((l) => `/api/stock/entrees/${l.entree.id}/factures`)
  const { aPermission } = useAuth()
  const peutCreerArticle = aPermission('STOCK_ARTICLE_GERER')
  const [creation, setCreation] = useState(false)
  const { donnees: categories } = useDonnees<CategorieVue[]>(creation ? '/api/stock/categories' : null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    if (lignes.length === 0) {
      setErreur('Ajoutez au moins un article livré.')
      return
    }
    try {
      await facture.envoyer(() =>
        api.post<EntreeDetail>(`/api/stock/magasins/${magasin.id}/entrees`, {
          fournisseur,
          numeroBonLivraison: bon,
          dateReception: date,
          observations,
          lignes: lignes.map((l) => ({
            articleId: l.article.id,
            quantite: Number(l.quantite),
            prixUnitaire: l.prixUnitaire ? Number(l.prixUnitaire) : null,
          })),
        }),
      )
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <>
      <Dialogue titre="Enregistrer une livraison" grande onFermer={facture.reste ? onFait : onFermer}>
        <form onSubmit={soumettre}>
          {facture.reste ?? (
            <>
              <div className="grille-2 pleine-largeur">
                <label>
                  Fournisseur
                  <input value={fournisseur} onChange={(e) => setFournisseur(e.target.value)} required />
                </label>
                <label>
                  N° du bon de livraison
                  <input value={bon} onChange={(e) => setBon(e.target.value)} />
                </label>
                <label>
                  Date de réception
                  <input type="date" value={date} max={aujourdhuiIso()} onChange={(e) => setDate(e.target.value)} required />
                </label>
                <label>
                  Observations
                  <input value={observations} onChange={(e) => setObservations(e.target.value)} />
                </label>
              </div>
              <ChoixArticles lignes={lignes} onChange={setLignes} avecPrix />
              {peutCreerArticle && (
                <p className="aide">
                  Article absent du catalogue ?{' '}
                  <button type="button" className="lien" onClick={() => setCreation(true)}>Créer un nouvel article</button>
                </p>
              )}
              {facture.champ}
            </>
          )}
          {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
          <div className="actions">
            <button type="button" className="secondaire" onClick={facture.reste ? onFait : onFermer}>
              {facture.reste ? 'Plus tard' : 'Annuler'}
            </button>
            <button type="submit">{facture.reste ? 'Envoyer la facture' : "Enregistrer l'entrée"}</button>
          </div>
        </form>
      </Dialogue>
      {creation && categories && (
        <EditionArticle
          article={null}
          categories={categories.filter((c) => c.actif)}
          onFermer={() => setCreation(false)}
          onEnregistre={(a) => {
            setCreation(false)
            setLignes([...lignes, { article: a, quantite: '1' }])
          }}
        />
      )}
    </>
  )
}
