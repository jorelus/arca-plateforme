import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'
import { quand } from './formats.ts'
import { PastilleEtat } from './Pastilles.tsx'
import type { Echeance } from './types.ts'

/** Entretiens, batteries, pneus, documents et compteurs à surveiller, les plus urgents d'abord. */
export default function PageEcheancesVehicules() {
  const { donnees, erreur } = useDonnees<Echeance[]>('/api/vehicules/echeances')
  const [toutes, setToutes] = useState(false)
  const lignes = donnees?.filter((e) => toutes || e.etat !== 'A_VENIR')
  return (
    <section>
      <h1>Échéances des véhicules</h1>
      <p className="aide">La logistique est prévenue chaque matin quand une échéance devient proche, puis si elle est dépassée.</p>
      <label className="case">
        <input type="checkbox" checked={toutes} onChange={(e) => setToutes(e.target.checked)} />
        Afficher aussi les échéances lointaines
      </label>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {lignes?.length === 0 && (
        <div className="etat-vide">
          <strong>Rien à prévoir pour le moment.</strong>
        </div>
      )}
      {lignes && lignes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>À faire</th>
              <th>Véhicule</th>
              <th>Quand</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {lignes.map((e) => (
              <tr key={`${e.nature}-${e.objetId}`}>
                <td>{e.libelle}</td>
                <td>
                  <Link to={`/vehicules/parc/${e.vehiculeId}`}>{e.vehicule}</Link>
                </td>
                <td>{quand(e)}</td>
                <td>
                  <PastilleEtat etat={e.etat} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
