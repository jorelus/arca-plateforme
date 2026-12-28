import { useState } from 'react'
import { api } from '../api/client.ts'
import { useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { Champ, Texte } from './Champs.tsx'
import type { PieceEntretien } from './types.ts'

/** Pièces demandées pour les véhicules, que le magasinier sert ou refuse (page du Stock). */
export default function PiecesVehiculesAServir() {
  const { donnees, erreur, recharger } = useDonnees<PieceEntretien[]>('/api/vehicules/pieces-a-servir')
  const [action, setAction] = useState<{ piece: PieceEntretien; refus: boolean } | null>(null)
  return (
    <>
      <h2>Pour les véhicules</h2>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && <p className="discret">Aucune pièce de véhicule à servir.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Quantité</th>
              <th>Pour le véhicule</th>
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
                <td>{p.vehicule}</td>
                <td className="actions-ligne">
                  <button className="lien" onClick={() => setAction({ piece: p, refus: false })}>
                    Servir
                  </button>
                  <button className="lien" onClick={() => setAction({ piece: p, refus: true })}>
                    Refuser
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {action && (
        <DialoguePiece
          {...action}
          onFermer={() => setAction(null)}
          onFait={() => {
            setAction(null)
            recharger()
          }}
        />
      )}
    </>
  )
}

/** Le magasin sert la pièce ou la refuse. */
function DialoguePiece({ piece: p, refus, onFermer, onFait }: { piece: PieceEntretien; refus: boolean; onFermer: () => void; onFait: () => void }) {
  const [quantite, setQuantite] = useState(String(p.quantite))
  const [motif, setMotif] = useState('')
  return (
    <FormulaireDialogue
      titre={`${refus ? 'Refuser' : 'Servir'} ${p.article}`}
      libelleEnvoi={refus ? 'Refuser' : 'Servir'}
      onFermer={onFermer}
      envoyer={async () => {
        await (refus
          ? api.post(`/api/vehicules/pieces/${p.id}/refus`, { texte: motif })
          : api.post(`/api/vehicules/pieces/${p.id}/service`, { quantite: Number(quantite) }))
        onFait()
      }}
    >
      {refus ? (
        <Texte libelle="Motif du refus" requis valeur={motif} onChange={setMotif} />
      ) : (
        <Champ
          libelle={`Quantité servie (demandée : ${p.quantite})`}
          type="number"
          min={1}
          max={p.quantite}
          required
          valeur={quantite}
          onChange={setQuantite}
        />
      )}
    </FormulaireDialogue>
  )
}
