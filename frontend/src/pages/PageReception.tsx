import { useParams } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'
import { Contenu } from '../composants/ReceptionObjet.tsx'
import type { RecuObjet } from '../composants/receptions.ts'
import { Recu } from '../composants/SignatureReception.tsx'

/** Reçu signé en pleine page : ouvert depuis la notification d'un directeur ou de la personne nommée. */
export default function PageReception() {
  const { objet, id } = useParams()
  const { donnees: s, erreur } = useDonnees<RecuObjet>(`/api/receptions/${objet}/${id}/signature`)
  return (
    <section>
      <h1>Réception signée</h1>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {s && <Recu recu={s} detail={<Contenu {...s} />} />}
    </section>
  )
}
