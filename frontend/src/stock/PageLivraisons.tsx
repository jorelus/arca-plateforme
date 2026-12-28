import { useState } from 'react'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { EtatFacture, Factures } from '../composants/Factures.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import MagasinCourant from './MagasinCourant.tsx'
import type { EntreeDetail, EntreeVue, MagasinVue, PageVue } from './types.ts'

/** Livraisons reçues au magasin, leurs articles et leurs factures ; celles dont la facture manque. */
export default function PageLivraisons() {
  return <MagasinCourant>{(m) => <Livraisons key={m.id} magasin={m} />}</MagasinCourant>
}

/** Livraisons d'un magasin et leurs factures, avec le filtre « Sans facture seulement ». */
function Livraisons({ magasin }: { magasin: MagasinVue }) {
  const { aPermission } = useAuth()
  const gerer = aPermission('STOCK_GERER')
  const [sansFacture, setSansFacture] = useState(false)
  const [page, setPage] = useState(0)
  const [ouverte, setOuverte] = useState<EntreeVue | null>(null)
  const { donnees, erreur, recharger } = useDonnees<PageVue<EntreeVue>>(
    `/api/stock/magasins/${magasin.id}/entrees?sansFacture=${sansFacture}&page=${page}&taille=25`,
  )
  return (
    <section>
      <h1>Livraisons et factures — {magasin.libelle}</h1>
      <p className="aide">Chaque livraison garde sa facture. Une nouvelle livraison s'enregistre depuis l'état du stock.</p>
      <div className="filtres">
        <label className="case">
          <input
            type="checkbox"
            checked={sansFacture}
            onChange={(e) => {
              setSansFacture(e.target.checked)
              setPage(0)
            }}
          />
          Sans facture seulement
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.total === 0 && (
        <div className="etat-vide">
          <strong>{sansFacture ? 'Aucune facture ne manque.' : 'Aucune livraison enregistrée.'}</strong>
        </div>
      )}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Reçue le</th>
              <th>Fournisseur</th>
              <th>Bon de livraison</th>
              <th>Observations</th>
              <th>Facture</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((l) => (
              <tr key={l.id}>
                <td>{dateFr(l.dateReception)}</td>
                <td>{l.fournisseur}</td>
                <td>{l.numeroBonLivraison ?? '—'}</td>
                <td>{l.observations}</td>
                <td>
                  <EtatFacture nombre={l.factures} gerer={gerer} onOuvrir={() => setOuverte(l)} />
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
      {ouverte && (
        <DialogueLivraison
          livraison={ouverte}
          gerer={gerer}
          onFermer={() => {
            // La liste se recharge à la fermeture : une livraison complétée peut avoir quitté le filtre et vidé la page.
            setOuverte(null)
            if (sansFacture) setPage(0)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Une livraison : ses articles, pour les comparer à la facture, et ses factures. */
function DialogueLivraison({ livraison: l, gerer, onFermer }: { livraison: EntreeVue; gerer: boolean; onFermer: () => void }) {
  const { donnees } = useDonnees<EntreeDetail>(`/api/stock/entrees/${l.id}`)
  return (
    <Dialogue titre={`Livraison de ${l.fournisseur}`} onFermer={onFermer}>
      <p>
        {[`Reçue le ${dateFr(l.dateReception)}`, l.numeroBonLivraison && `bon de livraison ${l.numeroBonLivraison}`]
          .filter(Boolean)
          .join(' · ')}
      </p>
      {donnees && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Quantité</th>
              <th>Prix unitaire</th>
            </tr>
          </thead>
          <tbody>
            {donnees.lignes.map((m) => (
              <tr key={m.id}>
                <td>{m.articleLibelle}</td>
                <td>{m.quantite} {m.unite}</td>
                <td>{m.prixUnitaire == null ? '—' : `${m.prixUnitaire.toLocaleString('fr-FR')} HTG`}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <h3>Facture</h3>
      <Factures url={`/api/stock/entrees/${l.id}/factures`} gerer={gerer} />
    </Dialogue>
  )
}
