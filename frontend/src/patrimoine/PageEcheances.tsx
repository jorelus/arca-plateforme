import { useState } from 'react'
import { Link } from 'react-router-dom'
import { dateFr, useDonnees } from '../composants/outils.ts'
import type { Echeance } from './types.ts'

/** Fins de garantie et expirations de licence à venir ou dépassées (INF-05). */
export default function PageEcheances() {
  const [jours, setJours] = useState(90)
  const { donnees, erreur } = useDonnees<Echeance[]>(`/api/patrimoine/echeances?jours=${jours}`)
  return (
    <section>
      <div className="titre-page">
        <h1>Échéances</h1>
      </div>
      <div className="filtres">
        <label>
          Jusqu'à
          <select value={jours} onChange={(e) => setJours(Number(e.target.value))}>
            <option value={30}>30 jours</option>
            <option value={90}>3 mois</option>
            <option value={180}>6 mois</option>
            <option value={365}>1 an</option>
          </select>
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucune échéance sur cette période.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Nature</th>
              <th>Objet</th>
              <th>Reste</th>
            </tr>
          </thead>
          <tbody>
            {donnees.map((e) => (
              <tr key={`${e.nature}-${e.objetId}`} className={e.joursRestants < 0 ? 'ligne-echec' : undefined}>
                <td>{dateFr(e.date)}</td>
                <td>{e.nature === 'GARANTIE' ? 'Fin de garantie' : 'Expiration de licence'}</td>
                <td>
                  {e.nature === 'GARANTIE' ? (
                    <Link to={`/patrimoine/biens/${e.objetId}`}>
                      {e.reference} – {e.libelle}
                    </Link>
                  ) : (
                    <Link to="/patrimoine/licences">
                      {e.libelle}
                      {e.reference && ` (${e.reference})`}
                    </Link>
                  )}
                </td>
                <td>
                  {e.joursRestants < 0
                    ? `Dépassée de ${-e.joursRestants} j`
                    : e.joursRestants === 0
                      ? "Aujourd'hui"
                      : `${e.joursRestants} j`}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p className="aide">Les gestionnaires reçoivent une notification le matin, 30 jours avant chaque échéance.</p>
    </section>
  )
}
