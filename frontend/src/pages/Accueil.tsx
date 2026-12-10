import { useAuth } from '../auth/useAuth.ts'

export default function Accueil() {
  const { etat } = useAuth()
  return (
    <section>
      <h1>Bienvenue, {etat.utilisateur?.nomComplet}</h1>
      <p>
        ARCA Gestion, la plateforme de gestion interne de l'Autorité de Régulation et de Contrôle des Assurances.
      </p>
    </section>
  )
}
