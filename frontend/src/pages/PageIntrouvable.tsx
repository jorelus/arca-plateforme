import { Link } from 'react-router-dom'

/** Page affichée pour une adresse inconnue. */
export default function PageIntrouvable() {
  return (
    <section>
      <h1>Page introuvable</h1>
      <p>
        Cette page n'existe pas. <Link to="/">Revenir à l'accueil</Link>
      </p>
    </section>
  )
}
