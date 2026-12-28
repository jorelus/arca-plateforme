import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'
import { useAccesVehicules } from './acces.ts'
import { km } from './formats.ts'
import FormulaireVehicule from './FormulaireVehicule.tsx'
import { PastilleEtat, PastilleVehicule } from './Pastilles.tsx'
import { LIBELLES_STATUT, LIBELLES_TYPE, type LigneVehicule, type StatutVehicule } from './types.ts'

/** Liste des véhicules du parc. Les véhicules réformés ne s'affichent que sur demande. */
export default function PageParc() {
  const { gerer, enregistrer = gerer } = useAccesVehicules()
  const naviguer = useNavigate()
  const [params, setParams] = useSearchParams()
  const statut = params.get('statut') as StatutVehicule | null
  const [recherche, setRecherche] = useState('')
  const [creation, setCreation] = useState(false)
  const { donnees, erreur } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const motif = recherche.trim().toLowerCase()
  const lignes = donnees
    ?.filter((v) => (statut ? v.statut === statut : v.statut !== 'REFORME'))
    .filter((v) => [v.immatriculation, v.libelle, v.affecteA].some((t) => t?.toLowerCase().includes(motif)))
  return (
    <section>
      <div className="titre-page">
        <h1>Parc de véhicules</h1>
        {enregistrer && <button onClick={() => setCreation(true)}>Nouveau véhicule</button>}
      </div>
      <div className="filtres">
        <label>
          Rechercher
          <input
            type="search"
            placeholder="Plaque, marque, bénéficiaire"
            value={recherche}
            onChange={(e) => setRecherche(e.target.value)}
          />
        </label>
        <label>
          État
          <select value={statut ?? ''} onChange={(e) => setParams(e.target.value ? { statut: e.target.value } : {})}>
            <option value="">Tous, sauf réformés</option>
            {Object.entries(LIBELLES_STATUT).map(([cle, l]) => (
              <option key={cle} value={cle}>
                {l}
              </option>
            ))}
          </select>
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {lignes?.length === 0 && (
        <div className="etat-vide">
          <strong>{donnees?.length === 0 ? "Aucun véhicule n'est encore enregistré." : 'Aucun véhicule ne correspond.'}</strong>
          {donnees?.length === 0 && enregistrer && <span className="discret">Ajoutez le premier avec « Nouveau véhicule ».</span>}
        </div>
      )}
      {lignes && lignes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Véhicule</th>
              <th>Type</th>
              <th>Places</th>
              <th>Compteur</th>
              <th>État</th>
              <th>Utilisation</th>
              <th>Échéance</th>
            </tr>
          </thead>
          <tbody>
            {lignes.map((v) => (
              <tr key={v.id}>
                <td>
                  <Link to={`/vehicules/parc/${v.id}`}>{v.immatriculation}</Link>
                  <div className="discret">
                    {v.libelle}
                    {v.annee && ` (${v.annee})`}
                  </div>
                </td>
                <td>{LIBELLES_TYPE[v.type]}</td>
                <td>{v.places}</td>
                <td>{km(v.kilometrage)}</td>
                <td>
                  <PastilleVehicule statut={v.statut} />
                </td>
                <td>
                  {v.enMissionA
                    ? `En mission : ${v.enMissionA}`
                    : v.affecteA
                      ? `Affecté à ${v.affecteA}`
                      : v.statut === 'EN_SERVICE' && 'Disponible'}
                </td>
                <td>{v.echeance && v.echeance !== 'A_VENIR' && <PastilleEtat etat={v.echeance} />}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {creation && (
        <FormulaireVehicule onFermer={() => setCreation(false)} onEnregistre={(v) => naviguer(`/vehicules/parc/${v.id}`)} />
      )}
    </section>
  )
}
