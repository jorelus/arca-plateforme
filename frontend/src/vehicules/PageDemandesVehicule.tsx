import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import type { PageVue } from '../rh/types.ts'
import { ACCES_VEHICULES, useAccesVehicules } from './acces.ts'
import { dateHeure } from './formats.ts'
import FormulaireDemande from './FormulaireDemande.tsx'
import { PastilleDemande } from './Pastilles.tsx'
import { LIBELLES_DEMANDE, type LigneDemande } from './types.ts'

type Vue = 'MIENNES' | 'A_VALIDER' | 'A_ATTRIBUER' | 'TOUTES'

/** Demandes de véhicule : les miennes, celles à valider, à attribuer, ou toutes celles que je vois. */
export default function PageDemandesVehicule() {
  const { aPermission } = useAuth()
  const { gerer } = useAccesVehicules()
  const naviguer = useNavigate()
  const [params, setParams] = useSearchParams()
  // Le gestionnaire du parc demande aussi, pour lui-même ou au nom d'un service.
  const demande = gerer || ACCES_VEHICULES.demander.some((p) => aPermission(p))
  const [creation, setCreation] = useState(params.get('nouvelle') === '1')
  const onglets: { vue: Vue; libelle: string; visible: boolean }[] = [
    { vue: 'A_VALIDER', libelle: 'À valider', visible: aPermission('VEHICULES_DEMANDE_VALIDER') },
    { vue: 'A_ATTRIBUER', libelle: 'À attribuer', visible: gerer },
    { vue: 'MIENNES', libelle: 'Mes demandes', visible: demande },
    { vue: 'TOUTES', libelle: 'Toutes', visible: true },
  ]
  const visibles = onglets.filter((o) => o.visible)
  const voulue = params.get('vue')
  const vue = visibles.find((o) => o.vue === voulue)?.vue ?? visibles[0].vue
  const statut = vue === 'TOUTES' ? (params.get('statut') ?? '') : ''
  const page = Number(params.get('page') ?? 0)
  const { donnees, erreur } = useDonnees<PageVue<LigneDemande>>(
    `/api/vehicules/demandes?vue=${vue}${statut && `&statut=${statut}`}&page=${page}&taille=25`,
  )
  // Change de page en gardant la vue et l'état choisis.
  const aller = (p: number) => setParams({ vue, ...(statut && { statut }), page: String(p) })
  return (
    <section>
      <div className="titre-page">
        <h1>Demandes de véhicule</h1>
        {demande && <button onClick={() => setCreation(true)}>Demander un véhicule</button>}
      </div>
      <div className="barre-actions" role="tablist">
        {visibles.map((o) => (
          <button
            key={o.vue}
            role="tab"
            aria-selected={o.vue === vue}
            className={o.vue === vue ? '' : 'secondaire'}
            onClick={() => setParams({ vue: o.vue })}
          >
            {o.libelle}
          </button>
        ))}
      </div>
      {vue === 'TOUTES' && (
        <div className="filtres">
          <label>
            État
            <select value={statut} onChange={(e) => setParams({ vue, ...(e.target.value && { statut: e.target.value }) })}>
              <option value="">Tous</option>
              {Object.entries(LIBELLES_DEMANDE).map(([cle, l]) => (
                <option key={cle} value={cle}>
                  {l}
                </option>
              ))}
            </select>
          </label>
        </div>
      )}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.elements.length === 0 && (
        <div className="etat-vide">
          <strong>{vue === 'A_VALIDER' ? 'Aucune demande ne vous attend.' : 'Aucune demande.'}</strong>
        </div>
      )}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Mission</th>
              <th>Demandeur</th>
              <th>Départ</th>
              <th>Retour prévu</th>
              <th>Passagers</th>
              <th>Véhicule</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((d) => (
              <tr key={d.id}>
                <td>
                  <Link to={`/vehicules/demandes/${d.id}`}>{d.destination}</Link>
                  <div className="discret">{d.direction}</div>
                </td>
                <td>{d.demandeur}</td>
                <td>{dateHeure(d.depart)}</td>
                <td>{dateHeure(d.retour)}</td>
                <td>{d.passagers}</td>
                <td>
                  {d.vehicule}
                  {d.conducteur && <div className="discret">{d.conducteur}</div>}
                </td>
                <td>
                  <PastilleDemande statut={d.statut} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => aller(page - 1)}>
            Précédente
          </button>
          <span>
            Page {page + 1} sur {donnees.pages}
          </span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => aller(page + 1)}>
            Suivante
          </button>
        </div>
      )}
      {creation && demande && (
        <FormulaireDemande
          auNomDe={gerer}
          onFermer={() => setCreation(false)}
          onEnregistre={(d) => naviguer(`/vehicules/demandes/${d.demande.id}`)}
        />
      )}
    </section>
  )
}
