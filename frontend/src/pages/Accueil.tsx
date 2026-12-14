import PageTableauDeBordAdministration from '../administration/PageTableauDeBordAdministration.tsx'
import { useAuth } from '../auth/useAuth.ts'
import { ACCES_RH } from '../rh/acces.ts'
import PageTableauDeBordRh from '../rh/PageTableauDeBordRh.tsx'

/**
 * Page d'accueil = tableau de bord (Orelus, 11 déc.) : chacun y voit les tableaux de bord des
 * modules qu'il gère. Les autres modules ajouteront le leur ici, un par un.
 */
export default function Accueil() {
  const { etat, aPermission } = useAuth()
  // Administrateur système (gestion des comptes) ; il n'a pas accès aux dossiers RH (RG-20).
  const administration = aPermission('SOCLE_UTILISATEUR_GERER')
  const rh = ACCES_RH.dossiers.some((p) => aPermission(p))
  return (
    <section>
      <h1>Bienvenue, {etat.utilisateur?.nomComplet}</h1>
      <p>
        SIGA, le système intégré de gestion de l'Autorité de Régulation et de Contrôle des Assurances.
      </p>
      {administration && <PageTableauDeBordAdministration />}
      {rh && <PageTableauDeBordRh />}
    </section>
  )
}
