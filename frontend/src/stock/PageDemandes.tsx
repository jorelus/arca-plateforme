import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixArticles, { type LigneSaisie } from './ChoixArticles.tsx'
import { LIBELLES_STATUT_DEMANDE, type DemandeDetail, type DemandeResume, type PageVue } from './types.ts'

type Vue = 'MES_DEMANDES' | 'A_VALIDER' | 'A_SERVIR' | 'TOUTES'

/** Demandes de fournitures (STK-03) : les miennes, celles à valider, à servir, ou toutes celles que je vois. */
export default function PageDemandes() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const [creation, setCreation] = useState(false)
  const navigate = useNavigate()

  const onglets: { vue: Vue; libelle: string; visible: boolean }[] = [
    { vue: 'MES_DEMANDES', libelle: 'Mes demandes', visible: aPermission('STOCK_DEMANDE_CREER') },
    {
      vue: 'A_VALIDER',
      libelle: 'À valider',
      visible: aPermission('STOCK_DEMANDE_VALIDER_SERVICE') || aPermission('STOCK_DEMANDE_VALIDER_DIRECTION'),
    },
    { vue: 'A_SERVIR', libelle: 'À servir', visible: aPermission('STOCK_GERER') },
    { vue: 'TOUTES', libelle: 'Toutes', visible: true },
  ]
  const visibles = onglets.filter((o) => o.visible)
  const vue = (visibles.find((o) => o.vue === params.get('vue'))?.vue ?? visibles[0].vue) as Vue
  const page = Number(params.get('page') ?? 0)
  const { donnees, erreur } = useDonnees<PageVue<DemandeResume>>(`/api/stock/demandes?vue=${vue}&page=${page}&taille=25`)

  return (
    <section>
      <div className="titre-page">
        <h1>Demandes de fournitures</h1>
        {aPermission('STOCK_DEMANDE_CREER') && <button onClick={() => setCreation(true)}>Nouvelle demande</button>}
      </div>
      <div className="barre-actions" role="tablist">
        {visibles.map((o) => (
          <button
            key={o.vue}
            role="tab"
            aria-selected={o.vue === vue}
            className={o.vue === vue ? '' : 'secondaire'}
            onClick={() => setParams({ vue: o.vue })}
          >
            {o.libelle}
          </button>
        ))}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucune demande.</p>}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>N°</th>
              <th>Service</th>
              <th>Demandeur</th>
              <th>Soumise le</th>
              <th>Articles</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((d) => (
              <tr key={d.id}>
                <td>
                  <Link to={`/stock/demandes/${d.id}`}>n° {d.id}</Link>
                  {d.objet && <div className="discret">{d.objet}</div>}
                </td>
                <td>{d.direction}</td>
                <td>{d.demandeur}</td>
                <td>{dateHeureFr(d.soumiseLe)}</td>
                <td>{d.nombreArticles}</td>
                <td>{LIBELLES_STATUT_DEMANDE[d.statut]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => setParams({ vue, page: String(page - 1) })}>Précédente</button>
          <span>Page {page + 1} sur {donnees.pages}</span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => setParams({ vue, page: String(page + 1) })}>
            Suivante
          </button>
        </div>
      )}
      {creation && (
        <NouvelleDemande onFermer={() => setCreation(false)} onCree={(id) => navigate(`/stock/demandes/${id}`)} />
      )}
    </section>
  )
}

/** Nouvelle demande de fournitures. */
function NouvelleDemande({ onFermer, onCree }: { onFermer: () => void; onCree: (id: number) => void }) {
  const [objet, setObjet] = useState('')
  const [lignes, setLignes] = useState<LigneSaisie[]>([])
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    if (lignes.length === 0) {
      setErreur('Ajoutez au moins un article.')
      return
    }
    try {
      const d = await api.post<DemandeDetail>('/api/stock/demandes', {
        objet,
        lignes: lignes.map((l) => ({ articleId: l.article.id, quantite: Number(l.quantite) })),
      })
      onCree(d.demande.id)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Nouvelle demande de fournitures" onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <p className="aide">
          La demande est faite pour votre service. Elle sera validée par le chef de service, puis par le directeur,
          avant d'être servie par le magasin.
        </p>
        <label>
          Objet (facultatif)
          <input value={objet} onChange={(e) => setObjet(e.target.value)} maxLength={500} />
        </label>
        <ChoixArticles lignes={lignes} onChange={setLignes} />
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Soumettre la demande</button>
        </div>
      </form>
    </Dialogue>
  )
}
