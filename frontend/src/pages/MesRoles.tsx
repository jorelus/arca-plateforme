import { Link } from 'react-router-dom'
import type { AttributionVue } from '../administration/types.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'

/**
 * Rôles du compte connecté, sous le mot de bienvenue : un compte peut en avoir plusieurs, chacun
 * sur une direction ou un service (ou toute l'ARCA). Le détail des périodes est dans « Mon profil ».
 */
export default function MesRoles() {
  const { donnees, erreur } = useDonnees<{ roles: AttributionVue[] }>('/api/profil')
  if (erreur) return <p className="discret">Vos rôles n'ont pas pu être chargés.</p>
  if (!donnees) return null
  const { roles } = donnees
  if (roles.length === 0) {
    return <p className="discret">Aucun rôle n'est attribué à votre compte pour le moment.</p>
  }
  const aujourdhui = aujourdhuiIso()
  return (
    <div className="mes-roles">
      <span id="mes-roles-titre">{roles.length > 1 ? 'Vos rôles' : 'Votre rôle'}</span>
      <ul aria-labelledby="mes-roles-titre">
        {roles.map((r) => (
          <li key={r.id}>
            <strong>{r.roleLibelle}</strong> – {r.directionLibelle ?? "Toute l'ARCA"}
            {r.directionId && !r.inclutSousDirections && ' (sans les entités rattachées)'}
            {r.dateDebut > aujourdhui && <em> (à partir du {dateFr(r.dateDebut)})</em>}
          </li>
        ))}
      </ul>
      <Link to="/profil">Détail</Link>
    </div>
  )
}
