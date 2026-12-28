import { useState } from 'react'
import { useDonnees } from '../composants/outils.ts'
import { useAccesVehicules } from './acces.ts'
import { DeclarationParc, TableauIncidents } from './Incidents.tsx'
import { LIBELLES_INCIDENT, type Incident, type TypeIncident } from './types.ts'

/** Accidents et pannes de tout le parc. */
export default function PageIncidents() {
  const { gerer, declarer = gerer } = useAccesVehicules()
  const { donnees, erreur, recharger } = useDonnees<Incident[]>('/api/vehicules/incidents')
  const [type, setType] = useState<TypeIncident | ''>('')
  const [clos, setClos] = useState(false)
  const [declaration, setDeclaration] = useState(false)
  const lignes = donnees?.filter((i) => (clos || !i.closLe) && (!type || i.type === type))
  return (
    <section>
      <div className="titre-page">
        <h1>Accidents et pannes</h1>
        {declarer && <button onClick={() => setDeclaration(true)}>Déclarer un accident ou une panne</button>}
      </div>
      <p className="aide">Le chauffeur peut aussi déclarer lui-même, avec ses photos, depuis « Mes missions ».</p>
      <div className="filtres">
        <label>
          Type
          <select value={type} onChange={(e) => setType(e.target.value as TypeIncident | '')}>
            <option value="">Accidents et pannes</option>
            {Object.entries(LIBELLES_INCIDENT).map(([cle, l]) => (
              <option key={cle} value={cle}>
                {l}
              </option>
            ))}
          </select>
        </label>
      </div>
      <label className="case">
        <input type="checkbox" checked={clos} onChange={(e) => setClos(e.target.checked)} />
        Afficher aussi les dossiers clos
      </label>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {lignes?.length === 0 && (
        <div className="etat-vide">
          <strong>{clos ? 'Aucun accident ni panne.' : 'Aucun dossier ouvert.'}</strong>
        </div>
      )}
      {!!lignes?.length && <TableauIncidents incidents={lignes} gerer={gerer} onChange={recharger} />}
      {declaration && (
        <DeclarationParc
          gerer={gerer}
          onFermer={() => setDeclaration(false)}
          onFait={() => {
            setDeclaration(false)
            recharger()
          }}
        />
      )}
    </section>
  )
}
