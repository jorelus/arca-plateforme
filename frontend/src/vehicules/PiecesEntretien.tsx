import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import { LIBELLES_STATUT_PIECE, type ArticleChoix } from '../patrimoine/types.ts'
import { Champ } from './Champs.tsx'
import type { Entretien, PieceEntretien } from './types.ts'

/** Pièces du Stock pour un entretien : demandées ici, servies par le magasinier. */
export default function PiecesEntretien({ entretien: e, gerer, onFermer }: { entretien: Entretien; gerer: boolean; onFermer: () => void }) {
  const { donnees: pieces, erreur, recharger } = useDonnees<PieceEntretien[]>(`/api/vehicules/entretiens/${e.id}/pieces`)
  const [recherche, setRecherche] = useState('')
  const { donnees: articles } = useDonnees<ArticleChoix[]>(
    gerer ? `/api/vehicules/articles?q=${encodeURIComponent(recherche)}` : null,
  )
  const [articleId, setArticleId] = useState<number | null>(null)
  const [quantite, setQuantite] = useState('1')
  const [erreurEnvoi, setErreurEnvoi] = useState<string | null>(null)

  // Demande une pièce au Stock.
  const demander = async (x: FormEvent) => {
    x.preventDefault()
    setErreurEnvoi(null)
    try {
      await api.post(`/api/vehicules/entretiens/${e.id}/pieces`, { articleId, quantite: Number(quantite) })
      setArticleId(null)
      setQuantite('1')
      recharger()
    } catch (ex) {
      setErreurEnvoi(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Pièces de l'entretien" onFermer={onFermer}>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {pieces?.length === 0 && <p className="discret">Aucune pièce demandée au Stock.</p>}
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
          <ChoixListe
            // Une nouvelle demande repart d'un champ vide.
            key={pieces?.length}
            libelle="Article"
            options={articles?.map((a) => ({ id: a.id, libelle: `${a.libelle} (${a.code})` })) ?? null}
            valeur={articleId}
            onChange={setArticleId}
            onRecherche={setRecherche}
            requis
            consigne="Choisissez un article dans la liste."
            vide="Aucun article trouvé."
          />
          <Champ libelle="Quantité" type="number" min={1} required valeur={quantite} onChange={setQuantite} />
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
