import { useState } from 'react'
import { api } from '../api/client.ts'
import { dateHeureFr, useDonnees } from '../composants/outils.ts'
import PiecesVehiculesAServir from '../vehicules/PiecesAServir.tsx'
import { FormulaireDialogue } from './DialoguesBien.tsx'
import type { Piece } from './types.ts'

/** Le magasinier sert ou refuse les pièces demandées pour une maintenance (décision d'Orelus, 10 déc.). */
export default function PagePiecesAServir() {
  const [version, setVersion] = useState(0)
  const { donnees, erreur } = useDonnees<Piece[]>(`/api/patrimoine/pieces-a-servir?v=${version}`)
  const [action, setAction] = useState<{ piece: Piece; nature: 'service' | 'refus' } | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  return (
    <section>
      <div className="titre-page">
        <h1>Pièces de maintenance</h1>
      </div>
      <p className="aide">
        Pièces demandées par le service informatique ou la logistique pour réparer un bien ou un véhicule. Les servir crée la sortie
        de stock.
      </p>
      {message && <p className="alerte alerte-info">{message}</p>}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <h2>Pour les biens du Patrimoine</h2>
      {donnees && donnees.length === 0 && <p className="discret">Aucune pièce à servir.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Quantité</th>
              <th>Pour le bien</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {donnees.map((p) => (
              <tr key={p.id}>
                <td>{p.article}</td>
                <td>
                  {p.quantite} {p.unite}
                </td>
                <td>
                  {p.numeroInventaire} – {p.bien}
                </td>
                <td className="actions-ligne">
                  <button className="lien" onClick={() => setAction({ piece: p, nature: 'service' })}>
                    Servir
                  </button>
                  <button className="lien" onClick={() => setAction({ piece: p, nature: 'refus' })}>
                    Refuser
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {action && (
        <DialogueTraitement
          piece={action.piece}
          nature={action.nature}
          onFermer={() => setAction(null)}
          onFait={(p) => {
            setAction(null)
            setVersion((v) => v + 1)
            setMessage(
              p.statut === 'SERVIE'
                ? `${p.quantiteServie} ${p.unite ?? ''} ${p.article} servi(s), le ${dateHeureFr(p.traiteeLe)}.`
                : `Demande de ${p.article} refusée.`,
            )
          }}
        />
      )}
      <PiecesVehiculesAServir />
    </section>
  )
}

/** Réponse à une demande de pièce : la servir ou la refuser. */
function DialogueTraitement({
  piece,
  nature,
  onFermer,
  onFait,
}: {
  piece: Piece
  nature: 'service' | 'refus'
  onFermer: () => void
  onFait: (p: Piece) => void
}) {
  const [quantite, setQuantite] = useState(String(piece.quantite))
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={nature === 'service' ? `Servir ${piece.article}` : `Refuser ${piece.article}`}
      libelleEnvoi={nature === 'service' ? 'Servir' : 'Refuser'}
      onFermer={onFermer}
      envoyer={async () => {
        const p =
          nature === 'service'
            ? await api.post<Piece>(`/api/patrimoine/pieces/${piece.id}/service`, { quantite: Number(quantite) })
            : await api.post<Piece>(`/api/patrimoine/pieces/${piece.id}/refus`, { texte: motif.trim() })
        onFait(p)
      }}
    >
      {nature === 'service' ? (
        <label>
          Quantité servie (demandée : {piece.quantite})
          <input
            type="number"
            min="1"
            max={piece.quantite}
            value={quantite}
            required
            onChange={(e) => setQuantite(e.target.value)}
          />
        </label>
      ) : (
        <label>
          Motif du refus
          <textarea value={motif} required onChange={(e) => setMotif(e.target.value)} />
        </label>
      )}
    </FormulaireDialogue>
  )
}
