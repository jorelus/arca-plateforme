import { Link } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'
import FicheDossier from './FicheDossier.tsx'
import type { DossierVue } from './types.ts'

/** Le dossier de l'agent connecté (RH-01), en lecture seule. */
export default function PageMonDossier() {
  const { donnees, erreur } = useDonnees<DossierVue | undefined>('/api/rh/mon-dossier')
  return (
    <section>
      <div className="titre-page">
        <h1>Mon dossier</h1>
        <Link to="/rh/conges">Mes congés</Link>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees === undefined && !erreur && (
        <p className="alerte alerte-info">
          Votre compte n'est relié à aucun dossier du personnel. Adressez-vous à la direction des ressources humaines.
        </p>
      )}
      {donnees && (
        <>
          <p className="aide">Une information est inexacte ? Signalez-la à la direction des ressources humaines.</p>
          <FicheDossier dossier={donnees} />
        </>
      )}
    </section>
  )
}
