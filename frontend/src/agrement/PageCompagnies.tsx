import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { useDonnees } from '../composants/outils.ts'
import FormulaireCompagnie from './FormulaireCompagnie.tsx'
import { saisieDe, versApi } from './saisie.ts'
import { PastilleCompagnie } from './Pastille.tsx'
import { LIBELLES_STATUT_COMPAGNIE, type Compagnie, type FicheCompagnie, type PageVue, type StatutCompagnie, type TypeCompagnie } from './types.ts'

/** Registre des compagnies (CER-03) : recherche, et enregistrement d'une compagnie approuvée. */
export default function PageCompagnies() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const [creation, setCreation] = useState(false)
  const navigate = useNavigate()
  const { donnees: types } = useDonnees<TypeCompagnie[]>('/api/agrement/types')

  const q = params.get('q') ?? ''
  const typeId = params.get('typeId') ?? ''
  const statut = params.get('statut') ?? ''
  const aControler = params.get('aControler') === 'true'
  const page = Number(params.get('page') ?? 0)
  const requete = new URLSearchParams({ page: String(page), taille: '25' })
  if (q) requete.set('q', q)
  if (typeId) requete.set('typeId', typeId)
  if (statut) requete.set('statut', statut)
  if (aControler) requete.set('aControler', 'true')
  const { donnees, erreur } = useDonnees<PageVue<Compagnie>>(`/api/agrement/compagnies?${requete}`)

  const filtrer = (cle: string, valeur: string) => {
    const p = new URLSearchParams(params)
    if (valeur) p.set(cle, valeur)
    else p.delete(cle)
    p.delete('page')
    setParams(p)
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Compagnies</h1>
        {aPermission('AGREMENT_COMPAGNIE_GERER') && (
          <button onClick={() => setCreation(true)}>Enregistrer une compagnie agréée</button>
        )}
      </div>
      <div className="filtres">
        <label>
          Nom ou sigle
          <input defaultValue={q} onBlur={(e) => filtrer('q', e.target.value.trim())}
            onKeyDown={(e) => e.key === 'Enter' && filtrer('q', (e.target as HTMLInputElement).value.trim())} />
        </label>
        <label>
          Type
          <select value={typeId} onChange={(e) => filtrer('typeId', e.target.value)}>
            <option value="">Tous</option>
            {types?.map((t) => <option key={t.id} value={t.id}>{t.libelle}</option>)}
          </select>
        </label>
        <label>
          Statut
          <select value={statut} onChange={(e) => filtrer('statut', e.target.value)}>
            <option value="">Tous</option>
            {(Object.keys(LIBELLES_STATUT_COMPAGNIE) as StatutCompagnie[]).map((s) => (
              <option key={s} value={s}>{LIBELLES_STATUT_COMPAGNIE[s]}</option>
            ))}
          </select>
        </label>
        <label className="case">
          <input type="checkbox" checked={aControler} onChange={(e) => filtrer('aControler', e.target.checked ? 'true' : '')} />
          Fiches à contrôler
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucune compagnie.</p>}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Raison sociale</th>
              <th>Type</th>
              <th>Identifiant légal</th>
              <th>Statut</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((c) => (
              <tr key={c.id}>
                <td>
                  <Link to={`/agrement/compagnies/${c.id}`}>{c.raisonSociale}</Link>
                  {c.sigle && <span className="discret"> ({c.sigle})</span>}
                  {!c.ficheControlee && <span className="pastille pastille-sensible">à contrôler</span>}
                </td>
                <td>{c.typeLibelle}</td>
                <td>{c.identifiantLegal}</td>
                <td><PastilleCompagnie statut={c.statut} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => filtrerPage(page - 1)}>Précédente</button>
          <span>Page {page + 1} sur {donnees.pages}</span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => filtrerPage(page + 1)}>Suivante</button>
        </div>
      )}
      {creation && (
        <Dialogue titre="Enregistrer une compagnie agréée" onFermer={() => setCreation(false)}>
          <FormulaireCompagnie
            initiale={saisieDe()}
            avecApprobation
            libelleBouton="Enregistrer"
            onAnnuler={() => setCreation(false)}
            onEnvoyer={async (s, approbation) => {
              const f = await api.post<FicheCompagnie>('/api/agrement/compagnies', {
                compagnie: versApi(s),
                approbation: { ...approbation, observations: approbation.observations || null },
              })
              navigate(`/agrement/compagnies/${f.compagnie.id}`)
            }}
          />
        </Dialogue>
      )}
    </section>
  )

  function filtrerPage(p: number) {
    const n = new URLSearchParams(params)
    n.set('page', String(p))
    setParams(n)
  }
}
