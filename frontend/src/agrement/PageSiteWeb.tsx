import { useState } from 'react'
import { api } from '../api/client.ts'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import type { PublicationSite, PublicationsSite } from './types.ts'

const STATUTS: Record<PublicationSite['statut'], string> = {
  EN_COURS: 'En cours', REUSSIE: 'Reçue par le site', ECHEC: 'Échec', NON_CONFIGUREE: 'Préparée, non envoyée',
}

/** Copie de nuit des noms vers le site web (CER-10) : historique, envoi immédiat, fichier. */
export default function PageSiteWeb() {
  const { donnees, erreur: erreurChargement, recharger } = useDonnees<PublicationsSite>('/api/agrement/site-web/publications')
  const [message, setMessage] = useState<string | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  // Envoie la liste au site web. Sans adresse réglée, la liste est préparée mais pas envoyée.
  const publier = async () => {
    setMessage(null)
    setErreur(null)
    setEnCours(true)
    try {
      const p = await api.post<PublicationSite>('/api/agrement/site-web/publications')
      if (p.statut === 'ECHEC') setErreur(p.message ?? 'Le site n\'a pas reçu la liste.')
      else setMessage(p.statut === 'REUSSIE' ? `Liste envoyée : ${p.nombre} nom(s).`
        : `Liste préparée (${p.nombre} nom(s)) mais non envoyée : l'adresse du site n'est pas réglée.`)
      recharger()
    } catch (e) {
      setErreur(messageErreur(e))
    } finally {
      setEnCours(false)
    }
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Site web : liste des noms</h1>
        <button onClick={publier} disabled={enCours}>Envoyer maintenant</button>
      </div>
      <p className="aide">
        Chaque nuit à 3 h, la liste des noms qui ne sont plus disponibles part vers le site web, qui fait la
        recherche du public lui-même. La liste ne contient que le nom, le sigle, le type et le statut.
        {donnees && <> Destination : {donnees.destination}. {donnees.nombreActuel} nom(s) seraient envoyés maintenant.</>}
      </p>
      {donnees && !donnees.configuree && (
        <p className="alerte alerte-attention">L'adresse du site n'est pas encore réglée : la liste est préparée chaque nuit, sans être envoyée.</p>
      )}
      {message && <p className="alerte alerte-succes" role="status">{message}</p>}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      {erreurChargement && <p className="alerte alerte-erreur">{erreurChargement}</p>}
      <p><a className="bouton secondaire" href="/api/agrement/site-web/liste">Télécharger la liste (JSON)</a></p>

      {donnees && donnees.publications.length === 0 && <p className="discret">Aucun envoi pour l'instant.</p>}
      {donnees && donnees.publications.length > 0 && (
        <table className="tableau">
          <caption>Derniers envois</caption>
          <thead><tr><th>Date</th><th>Résultat</th><th>Noms</th><th>Déclenché par</th><th>Détail</th></tr></thead>
          <tbody>
            {donnees.publications.map((p) => (
              <tr key={p.id}>
                <td>{dateHeureFr(p.debut)}</td>
                <td>{STATUTS[p.statut]}</td>
                <td>{p.nombre}</td>
                <td>{p.lancePar ? 'Un agent' : 'Envoi de la nuit'}</td>
                <td>{p.message ?? <span className="empreinte" title="Empreinte SHA-256">{p.empreinteSha256?.slice(0, 16)}…</span>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
