import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import FormulaireAgent from './FormulaireAgent.tsx'
import {
  LIBELLES_STATUT_AGENT,
  LIBELLES_STATUT_EMPLOI,
  type AgentResume,
  type EntiteVue,
  type PageVue,
  type StatutAgent,
} from './types.ts'

/** Recherche dans les dossiers du personnel (RH-01). */
export default function PagePersonnel() {
  const { aPermission } = useAuth()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const [saisie, setSaisie] = useState(params.get('q') ?? '')
  const [creation, setCreation] = useState(false)
  const q = params.get('q') ?? ''
  const statut = params.get('statut') ?? ''
  const directionId = params.get('directionId') ?? ''
  const page = Number(params.get('page') ?? 0)
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')

  const requete = new URLSearchParams()
  if (q) requete.set('q', q)
  if (statut) requete.set('statut', statut)
  if (directionId) requete.set('directionId', directionId)
  requete.set('page', String(page))
  const { donnees, erreur } = useDonnees<PageVue<AgentResume>>(`/api/rh/agents?${requete}`)

  const changer = (cle: string, valeur: string) => {
    const p = new URLSearchParams(params)
    if (valeur) p.set(cle, valeur)
    else p.delete(cle)
    p.delete('page')
    setParams(p)
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Personnel</h1>
        {aPermission('RH_DOSSIER_GERER') && <button onClick={() => setCreation(true)}>Nouveau dossier</button>}
      </div>
      <form
        className="filtres"
        onSubmit={(e) => {
          e.preventDefault()
          changer('q', saisie.trim())
        }}
      >
        <label>
          Nom ou matricule
          <input type="search" value={saisie} onChange={(e) => setSaisie(e.target.value)} />
        </label>
        <label>
          Situation
          <select value={statut} onChange={(e) => changer('statut', e.target.value)}>
            <option value="">Toutes</option>
            {(Object.keys(LIBELLES_STATUT_AGENT) as StatutAgent[]).map((s) => (
              <option key={s} value={s}>
                {LIBELLES_STATUT_AGENT[s]}
              </option>
            ))}
          </select>
        </label>
        {entites && (
          <ChoixEntite
            libelle="Affectation"
            entites={entites}
            valeur={directionId ? Number(directionId) : null}
            onChange={(id) => changer('directionId', id === null ? '' : String(id))}
            videAutorise
            libelleVide="Toutes"
          />
        )}
        <button type="submit">Rechercher</button>
      </form>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucun dossier.</p>}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Matricule</th>
              <th>Nom</th>
              <th>Poste</th>
              <th>Affectation</th>
              <th>Statut</th>
              <th>Situation</th>
              <th>Compte</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((a) => (
              <tr key={a.id}>
                <td>{a.matricule}</td>
                <td>
                  <Link to={`/rh/personnel/${a.id}`}>
                    {a.nom} {a.prenom}
                  </Link>
                </td>
                <td>{a.poste}</td>
                <td>{a.direction}</td>
                <td>{LIBELLES_STATUT_EMPLOI[a.statutEmploi]}</td>
                <td>{LIBELLES_STATUT_AGENT[a.statut]}</td>
                <td>{a.aUnCompte ? 'Oui' : 'Non'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => changerPage(page - 1)}>
            Précédente
          </button>
          <span>
            Page {page + 1} sur {donnees.pages}
          </span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => changerPage(page + 1)}>
            Suivante
          </button>
        </div>
      )}
      <p className="aide">L'ouverture d'un dossier est inscrite au journal d'audit.</p>
      {creation && (
        <FormulaireAgent onFermer={() => setCreation(false)} onEnregistre={(d) => navigate(`/rh/personnel/${d.agent.id}`)} />
      )}
    </section>
  )

  function changerPage(n: number) {
    const p = new URLSearchParams(params)
    p.set('page', String(n))
    setParams(p)
  }
}
