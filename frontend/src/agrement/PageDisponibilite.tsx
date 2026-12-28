import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { messageErreur } from '../composants/outils.ts'
import { LIBELLES_STATUT_COMPAGNIE, type Correspondance, type Disponibilite } from './types.ts'

const RESULTATS = {
  DISPONIBLE: { libelle: 'Disponible', classe: 'alerte-succes', texte: 'Aucune compagnie du registre ne porte ce nom ni un nom proche.' },
  INDISPONIBLE: { libelle: 'Indisponible', classe: 'alerte-erreur', texte: 'Une compagnie du registre porte déjà ce nom (après normalisation).' },
  A_VERIFIER: { libelle: 'À vérifier', classe: 'alerte-attention', texte: 'Des noms proches existent : comparez-les avant de répondre.' },
}

/** Recherche de disponibilité d'un nom, au guichet (CER-02, D-27). */
export default function PageDisponibilite() {
  const { aPermission } = useAuth()
  const [nom, setNom] = useState('')
  const [reponse, setReponse] = useState<Disponibilite | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const ficheLisible = aPermission('AGREMENT_REGISTRE_CONSULTER') || aPermission('AGREMENT_COMPAGNIE_GERER')

  const chercher = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      setReponse(await api.get<Disponibilite>(`/api/agrement/disponibilite?nom=${encodeURIComponent(nom)}`))
    } catch (ex) {
      setReponse(null)
      setErreur(messageErreur(ex))
    }
  }

  // Tableau des compagnies trouvées ; la ressemblance ne s'affiche que pour les noms proches.
  const tableau = (titre: string, liste: Correspondance[], ressemblance: boolean) =>
    liste.length > 0 && (
      <>
        <h2>{titre}</h2>
        <table className="tableau">
          <thead>
            <tr>
              <th>Compagnie</th>
              <th>Type</th>
              <th>Statut</th>
              {ressemblance && <th>Ressemblance</th>}
            </tr>
          </thead>
          <tbody>
            {liste.map((c) => (
              <tr key={c.id}>
                <td>
                  {ficheLisible ? <Link to={`/agrement/compagnies/${c.id}`}>{c.raisonSociale}</Link> : c.raisonSociale}
                  {c.sigle && <span className="discret"> ({c.sigle})</span>}
                </td>
                <td>{c.typeLibelle}</td>
                <td>{LIBELLES_STATUT_COMPAGNIE[c.statut]}</td>
                {ressemblance && <td>{Math.round(c.ressemblance * 100)} %</td>}
              </tr>
            ))}
          </tbody>
        </table>
      </>
    )

  return (
    <section>
      <div className="titre-page">
        <h1>Disponibilité d'un nom</h1>
      </div>
      <form onSubmit={chercher} className="filtres">
        <label>
          Nom recherché
          <input value={nom} onChange={(e) => setNom(e.target.value)} required maxLength={200} autoFocus />
        </label>
        <div className="actions">
          <button type="submit">Vérifier</button>
        </div>
      </form>
      <p className="aide">
        Le nom est comparé sans majuscules, accents, ponctuation ni forme juridique (SA, SARL, Cie…). Les noms des
        compagnies suspendues ou retirées restent indisponibles. Résultat indicatif, sans valeur de réservation.
      </p>
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      {reponse && (
        <>
          <p className={`alerte ${RESULTATS[reponse.resultat].classe}`} role="status">
            <strong>{RESULTATS[reponse.resultat].libelle}</strong> : {RESULTATS[reponse.resultat].texte}
            <br />
            <span className="discret">Forme comparée : {reponse.nomNormalise}</span>
          </p>
          {tableau('Même nom', reponse.identiques, false)}
          {tableau('Noms proches', reponse.similaires, true)}
        </>
      )}
    </section>
  )
}
