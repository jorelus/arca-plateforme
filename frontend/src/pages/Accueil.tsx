import { useAuth } from '../auth/useAuth.ts'

export default function Accueil() {
  const { etat } = useAuth()
  return (
    <section>
      <h1>Bienvenue, {etat.utilisateur?.nomComplet}</h1>
      <p>
        SIGA, le système intégré de gestion de l'Autorité de Régulation et de Contrôle des Assurances.
      </p>
    </section>
  )
}
