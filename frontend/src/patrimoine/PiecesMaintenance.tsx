import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import { LIBELLES_STATUT_PIECE, type ArticleChoix, type Maintenance, type Piece } from './types.ts'

/** Pièces du Stock pour une maintenance : demandées ici, servies par le magasinier. */
export default function PiecesMaintenance({
  maintenance,
  gerer,
  onFermer,
}: {
  maintenance: Maintenance
  gerer: boolean
  onFermer: () => void
}) {
  const [version, setVersion] = useState(0)
  const { donnees: pieces, erreur } = useDonnees<Piece[]>(`/api/patrimoine/maintenances/${maintenance.id}/pieces?v=${version}`)
  const [recherche, setRecherche] = useState('')
  const { donnees: articles } = useDonnees<ArticleChoix[]>(
    gerer ? `/api/patrimoine/articles?q=${encodeURIComponent(recherche.trim())}` : null,
  )
  const [articleId, setArticleId] = useState<number | null>(null)
  const [quantite, setQuantite] = useState('1')
  const [erreurEnvoi, setErreurEnvoi] = useState<string | null>(null)

  const demander = async (e: FormEvent) => {
    e.preventDefault()
    setErreurEnvoi(null)
    try {
      await api.post(`/api/patrimoine/maintenances/${maintenance.id}/pieces`, { articleId, quantite: Number(quantite) })
      setArticleId(null)
      setQuantite('1')
      setVersion((v) => v + 1)
    } catch (ex) {
      setErreurEnvoi(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Pièces de la maintenance" onFermer={onFermer}>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {pieces && pieces.length === 0 && <p className="discret">Aucune pièce demandée.</p>}
      {pieces && pieces.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Demandé</th>
              <th>Servi</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {pieces.map((p) => (
              <tr key={p.id}>
                <td>{p.article}</td>
                <td>
                  {p.quantite} {p.unite}
                </td>
                <td>{p.quantiteServie}</td>
                <td>
                  {LIBELLES_STATUT_PIECE[p.statut] ?? p.statut}
                  {p.motifRefus && ` : ${p.motifRefus}`}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {gerer && (
        <form onSubmit={demander}>
          <h3>Demander une pièce au magasin</h3>
          <label>
            Rechercher un article
            <input type="search" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
          </label>
          <label>
            Article
            <select
              value={articleId ?? ''}
              required
              onChange={(e) => setArticleId(e.target.value === '' ? null : Number(e.target.value))}
            >
              <option value="">— Choisir —</option>
              {articles?.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.libelle} ({a.code})
                </option>
              ))}
            </select>
          </label>
          <label>
            Quantité
            <input type="number" min="1" value={quantite} required onChange={(e) => setQuantite(e.target.value)} />
          </label>
          {erreurEnvoi && (
            <p className="alerte alerte-erreur" role="alert">
              {erreurEnvoi}
            </p>
          )}
          <div className="actions">
            <button type="submit">Demander la pièce</button>
          </div>
          <p className="aide">Le magasinier est prévenu ; il sert la pièce depuis le Stock.</p>
        </form>
      )}
    </Dialogue>
  )
}
