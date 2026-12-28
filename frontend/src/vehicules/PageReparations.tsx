import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { DialogueDemandeReparation } from './DialoguesReparation.tsx'
import { htg } from './formats.ts'
import { PastilleReparation } from './Pastilles.tsx'
import { REPARATION_FINIE, type LigneReparation } from './types.ts'

const ETATS = { '': 'En cours', 'a-traiter': 'À traiter par vous', toutes: 'Toutes' }

/** Demandes de réparation que l'agent connecté peut suivre : les siennes, celles de ses véhicules, ou tout le parc. */
export default function PageReparations() {
  const [params, setParams] = useSearchParams()
  const etat = params.get('etat') ?? ''
  const { donnees, erreur } = useDonnees<LigneReparation[]>('/api/vehicules/reparations')
  const { donnees: vehicules } = useDonnees<{ id: number; libelle: string }[]>('/api/vehicules/reparations/vehicules')
  const [demande, setDemande] = useState(false)
  const lignes = donnees?.filter((r) => etat === 'toutes' || (etat === 'a-traiter' ? r.aDecider : !REPARATION_FINIE.includes(r.statut)))
  return (
    <section>
      <div className="titre-page">
        <h1>Demandes de réparation</h1>
        {!!vehicules?.length && <button onClick={() => setDemande(true)}>Demander une réparation</button>}
      </div>
      <div className="filtres">
        <label>
          Afficher
          <select value={etat} onChange={(e) => setParams(e.target.value ? { etat: e.target.value } : {}, { replace: true })}>
            {Object.entries(ETATS).map(([cle, libelle]) => (
              <option key={cle} value={cle}>
                {libelle}
              </option>
            ))}
          </select>
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {lignes?.length === 0 && (
        <div className="etat-vide">
          <strong>{etat === 'a-traiter' ? 'Aucune demande ne vous attend.' : etat ? 'Aucune demande.' : 'Aucune demande en cours.'}</strong>
          {vehicules?.length === 0 && <p>Vous pourrez demander une réparation dès qu'un véhicule vous sera confié, à vous ou à votre service.</p>}
        </div>
      )}
      {!!lignes?.length && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Demande</th>
              <th>Véhicule</th>
              <th>Problème</th>
              <th>Demandée par</th>
              <th>Devis</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {lignes.map((r) => (
              <tr key={r.id}>
                <td>
                  <Link to={`/vehicules/reparations/${r.id}`}>n° {r.id}</Link>
                  <div className="discret">{dateFr(r.date)}</div>
                </td>
                <td>{r.vehicule}</td>
                <td>{r.probleme}</td>
                <td>{r.demandeur}</td>
                <td>{htg(r.devis)}</td>
                <td>
                  <PastilleReparation statut={r.statut} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {demande && <DialogueDemandeReparation vehicules={vehicules ?? []} onFermer={() => setDemande(false)} />}
    </section>
  )
}
