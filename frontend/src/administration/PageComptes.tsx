import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import ChoixDirection from '../composants/ChoixDirection.tsx'
import { useDonnees } from '../composants/outils.ts'
import FormulaireCompte from './FormulaireCompte.tsx'
import MotDePasseAffiche from './MotDePasseAffiche.tsx'
import { LIBELLES_STATUT, type DirectionVue, type PageVue, type Statut, type UtilisateurVue } from './types.ts'

/** Comptes des agents (SOC-01). La liste est cloisonnée par le serveur. */
export default function PageComptes() {
  const { aPermission } = useAuth()
  const [texte, setTexte] = useState('')
  const [directionId, setDirectionId] = useState<number | null>(null)
  const [statut, setStatut] = useState<Statut | ''>('ACTIF')
  const [page, setPage] = useState(0)
  const [creation, setCreation] = useState(false)
  const [cree, setCree] = useState<{ identifiant: string; motDePasse: string } | null>(null)

  const params = new URLSearchParams({ page: String(page), taille: '25' })
  if (texte.trim()) params.set('q', texte.trim())
  if (directionId) params.set('directionId', String(directionId))
  if (statut) params.set('statut', statut)
  const { donnees, erreur, recharger } = useDonnees<PageVue<UtilisateurVue>>(`/api/utilisateurs?${params}`)
  const { donnees: directions } = useDonnees<DirectionVue[]>('/api/directions')

  return (
    <section>
      <div className="titre-page">
        <h1>Comptes</h1>
        {aPermission('SOCLE_UTILISATEUR_GERER') && <button onClick={() => setCreation(true)}>Nouveau compte</button>}
      </div>
      {cree && (
        <MotDePasseAffiche
          titre={`Compte « ${cree.identifiant} » créé`}
          motDePasse={cree.motDePasse}
          onFermer={() => setCree(null)}
        />
      )}
      <div className="filtres">
        <label>
          Recherche
          <input
            value={texte}
            onChange={(e) => {
              setTexte(e.target.value)
              setPage(0)
            }}
            placeholder="Nom, prénom, identifiant, fonction"
          />
        </label>
        {directions && (
          <ChoixDirection
            libelle="Rattachement"
            directions={directions}
            valeur={directionId}
            onChange={(id) => {
              setDirectionId(id)
              setPage(0)
            }}
            videAutorise
            libelleVide="Toutes"
          />
        )}
        <label>
          Statut
          <select
            value={statut}
            onChange={(e) => {
              setStatut(e.target.value as Statut | '')
              setPage(0)
            }}
          >
            <option value="">Tous</option>
            {Object.entries(LIBELLES_STATUT).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <table className="tableau">
        <thead>
          <tr>
            <th>Nom</th>
            <th>Identifiant</th>
            <th>Fonction</th>
            <th>Rattachement</th>
            <th>Statut</th>
          </tr>
        </thead>
        <tbody>
          {donnees?.elements.map((u) => (
            <tr key={u.id}>
              <td>
                <Link to={`/administration/comptes/${u.id}`}>
                  {u.nom} {u.prenom}
                </Link>
              </td>
              <td>{u.identifiant}</td>
              <td>{u.fonction}</td>
              <td>{u.directionLibelle}</td>
              <td>
                {LIBELLES_STATUT[u.statut]}
                {u.verrouille && <span className="pastille pastille-sensible">verrouillé</span>}
              </td>
            </tr>
          ))}
          {donnees && donnees.elements.length === 0 && (
            <tr>
              <td colSpan={5} className="discret">
                Aucun compte ne correspond.
              </td>
            </tr>
          )}
        </tbody>
      </table>
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button className="secondaire" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Précédent
          </button>
          <span>
            Page {page + 1} sur {donnees.pages} · {donnees.total} comptes
          </span>
          <button className="secondaire" disabled={page + 1 >= donnees.pages} onClick={() => setPage(page + 1)}>
            Suivant
          </button>
        </div>
      )}
      {creation && directions && (
        <FormulaireCompte
          directions={directions}
          onFermer={() => setCreation(false)}
          onCree={(identifiant, motDePasse) => {
            setCreation(false)
            setCree({ identifiant, motDePasse })
            recharger()
          }}
        />
      )}
    </section>
  )
}
