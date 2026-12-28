import { EtatReception } from './SignatureReception.tsx'
import { receptionDe, type EtatRemise, type ObjetRemis, type RecuObjet } from './receptions.ts'

/** Signature d'une remise du Stock ou du Patrimoine, dans les listes et les fiches ; rien si elle ne se signe pas. */
export default function ReceptionObjet({
  objet,
  etat,
  ouvrir,
  onFait,
}: {
  objet: ObjetRemis
  etat: EtatRemise | undefined
  /** La remise vient d'être enregistrée : on fait signer tout de suite. */
  ouvrir?: boolean
  onFait: () => void
}) {
  if (!etat) return null
  return (
    <EtatReception<RecuObjet>
      reception={receptionDe(objet, etat)}
      remettre={etat.remettre}
      ouvrir={ouvrir}
      onFait={onFait}
      contenu={<Contenu {...etat} />}
      detailRecu={(s) => <Contenu {...s} />}
    />
  )
}

/** Ce qui est remis, et à qui. */
export function Contenu({ contenu, beneficiaire }: { contenu: string; beneficiaire: string }) {
  return (
    <>
      <strong>{contenu}</strong>
      <div className="discret">Pour : {beneficiaire}</div>
    </>
  )
}
