import { DialogueSignature as DialogueCommun, EtatReception } from '../composants/SignatureReception.tsx'
import { detailBons, htg, montantBons } from './formats.ts'
import type { RemiseASigner } from './remises.ts'
import { NumerosDeBons } from './StockBons.tsx'
import type { RecuSigne } from './types.ts'

/** Signature d'une remise de bons ; {@code remettre} : l'agent remet ces bons et peut faire signer sur son écran. */
export function EtatSignature({ remise, remettre, onFait }: { remise: RemiseASigner; remettre?: boolean; onFait: () => void }) {
  return (
    <EtatReception<RecuSigne>
      reception={remise}
      remettre={remettre}
      onFait={onFait}
      contenu={<BonsRecus remise={remise} />}
      detailRecu={(s) => (
        <>
          <strong>{htg(s.montant)}</strong>
          <div>{s.bons}</div>
          <div className="discret">Pour : {s.beneficiaire}</div>
        </>
      )}
    />
  )
}

/** Fenêtre de signature ouverte dès que les bons sont remis. */
export function DialogueSignature({ remise, onFermer, onFait }: { remise: RemiseASigner; onFermer: () => void; onFait: () => void }) {
  return <DialogueCommun reception={remise} contenu={<BonsRecus remise={remise} />} onFermer={onFermer} onFait={onFait} />
}

/** Ce que la personne reçoit : elle le lit avant de signer. */
function BonsRecus({ remise: r }: { remise: RemiseASigner }) {
  return (
    <>
      <strong>{htg(montantBons(r.coupures))}</strong> en bons de carburant
      <div>{detailBons(r.coupures)}</div>
      <NumerosDeBons plages={r.numeros} />
      <div className="discret">Pour : {r.pour}</div>
    </>
  )
}
