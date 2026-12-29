import { useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { useDonnees } from '../composants/outils.ts'
import { ACCES_RH } from './acces.ts'
import DemandesPoste from './DemandesPoste.tsx'
import type { PosteVacant } from './postes.ts'
import TableauDesPostes from './TableauDesPostes.tsx'

/** Postes prévus, occupés et vacants, demandes de poste, et postes vacants ouverts à tout le personnel. */
export default function PagePostes() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const consulte = ACCES_RH.postes.some(aPermission)
  const onglets = [
    { vue: 'tableau', libelle: 'Tableau des postes', visible: consulte },
    { vue: 'demandes', libelle: 'Demandes de poste', visible: consulte },
    { vue: 'vacants', libelle: 'Postes vacants', visible: true },
  ].filter((o) => o.visible)
  // ?demander=12 (avis « poste vacant ») ouvre directement la demande pour ce poste.
  const demander = params.get('demander')
  const vue =
    consulte && demander ? 'demandes' : (onglets.find((o) => o.vue === params.get('vue'))?.vue ?? onglets[0].vue)

  return (
    <section>
      <div className="titre-page">
        <h1>Postes</h1>
      </div>
      {onglets.length > 1 && (
        <div className="barre-actions" role="tablist">
          {onglets.map((o) => (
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
      )}
      {vue === 'tableau' && <TableauDesPostes onDemander={(id) => setParams({ demander: String(id) })} />}
      {vue === 'demandes' && (
        <DemandesPoste
          posteDemande={demander ? Number(demander) : null}
          onFermerDemande={() => demander && setParams({ vue: 'demandes' })}
        />
      )}
      {vue === 'vacants' && <PostesVacants />}
    </section>
  )
}

/** Liste des postes vacants, communiquée à tout le personnel (décret du 17 mai 2005, art. 34). */
function PostesVacants() {
  const { donnees, erreur } = useDonnees<PosteVacant[]>('/api/rh/postes/vacants')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p>Chargement…</p>
  if (donnees.length === 0) {
    return (
      <div className="etat-vide">
        <strong>Aucun poste vacant.</strong>
        <span className="discret">Les postes vacants de l'ARCA s'affichent ici dès qu'ils se libèrent.</span>
      </div>
    )
  }
  return (
    <>
      <p className="discret">
        Postes vacants de l'ARCA, communiqués à tout le personnel (décret du 17 mai 2005, art. 34). Pour postuler,
        adressez-vous à la direction des ressources humaines.
      </p>
      <table className="tableau">
        <thead>
          <tr>
            <th>Poste</th>
            <th>Direction ou service</th>
            <th>Catégorie</th>
            <th>Places</th>
          </tr>
        </thead>
        <tbody>
          {donnees.map((p) => (
            <tr key={`${p.direction}-${p.intitule}`}>
              <td>
                <strong>{p.intitule}</strong>
                {p.profil && <div className="discret texte-multiligne">{p.profil}</div>}
              </td>
              <td>{p.direction}</td>
              <td>{p.categorie}</td>
              <td>{p.vacants}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
