import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { messageErreur } from '../composants/outils.ts'
import type { Etiquette } from './types.ts'

/** Planche d'étiquettes à code QR (INF-09, D-24), prête à imprimer. */
export default function PageEtiquettes() {
  const [params] = useSearchParams()
  const ids = (params.get('biens') ?? '')
    .split(',')
    .map(Number)
    .filter((n) => n > 0)
  const cle = ids.join(',')
  const [etiquettes, setEtiquettes] = useState<Etiquette[] | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  useEffect(() => {
    if (!cle) return
    let annule = false
    api
      .post<Etiquette[]>('/api/patrimoine/etiquettes', { biens: cle.split(',').map(Number) })
      .then((e) => !annule && setEtiquettes(e))
      .catch((e) => !annule && setErreur(messageErreur(e)))
    return () => {
      annule = true
    }
  }, [cle])

  if (!cle) return <p className="discret">Choisissez des biens dans la liste des biens.</p>
  return (
    <section>
      <div className="titre-page">
        <h1>Étiquettes</h1>
        <button onClick={() => window.print()} disabled={!etiquettes}>
          Imprimer
        </button>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {etiquettes && (
        <div className="planche-etiquettes">
          {etiquettes.map((e) => (
            <div key={e.id} className="etiquette">
              <img src={`data:image/svg+xml;utf8,${encodeURIComponent(e.qrSvg)}`} alt={`Code QR ${e.numeroInventaire}`} />
              <div>
                <strong>ARCA</strong>
                <div className="etiquette-numero">{e.numeroInventaire}</div>
                <div>{e.libelle}</div>
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  )
}
