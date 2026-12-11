import { Link, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { PastilleCertificat } from './Pastille.tsx'
import { LIBELLES_STATUT_CERTIFICAT, type CertificatResume, type PageVue, type StatutCertificat, type TypeCompagnie } from './types.ts'

/** Registre des certificats (CER-09) : filtres, consultation tracée et export CSV. */
export default function PageCertificats() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  const { donnees: types } = useDonnees<TypeCompagnie[]>('/api/agrement/types')
  const filtres = new URLSearchParams()
  for (const cle of ['q', 'typeId', 'statut', 'du', 'au']) {
    const v = params.get(cle)
    if (v) filtres.set(cle, v)
  }
  const page = Number(params.get('page') ?? 0)
  const { donnees, erreur } = useDonnees<PageVue<CertificatResume>>(
    `/api/agrement/certificats?${filtres}${filtres.size ? '&' : ''}page=${page}&taille=25`,
  )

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
        <h1>Registre des certificats</h1>
        {aPermission('AGREMENT_REGISTRE_EXPORTER') && (
          <a className="bouton secondaire" href={`/api/agrement/certificats/export?${filtres}`}>Exporter (CSV)</a>
        )}
      </div>
      <div className="filtres">
        <label>
          Compagnie ou numéro
          <input defaultValue={params.get('q') ?? ''} onBlur={(e) => filtrer('q', e.target.value.trim())}
            onKeyDown={(e) => e.key === 'Enter' && filtrer('q', (e.target as HTMLInputElement).value.trim())} />
        </label>
        <label>
          Type
          <select value={params.get('typeId') ?? ''} onChange={(e) => filtrer('typeId', e.target.value)}>
            <option value="">Tous</option>
            {types?.map((t) => <option key={t.id} value={t.id}>{t.libelle}</option>)}
          </select>
        </label>
        <label>
          Statut
          <select value={params.get('statut') ?? ''} onChange={(e) => filtrer('statut', e.target.value)}>
            <option value="">Tous</option>
            {(Object.keys(LIBELLES_STATUT_CERTIFICAT) as StatutCertificat[]).map((s) => (
              <option key={s} value={s}>{LIBELLES_STATUT_CERTIFICAT[s]}</option>
            ))}
          </select>
        </label>
        <label>
          Émis du
          <input type="date" value={params.get('du') ?? ''} onChange={(e) => filtrer('du', e.target.value)} />
        </label>
        <label>
          au
          <input type="date" value={params.get('au') ?? ''} onChange={(e) => filtrer('au', e.target.value)} />
        </label>
      </div>
      <p className="aide">Chaque consultation du registre est inscrite au journal d'audit.</p>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.elements.length === 0 && <p className="discret">Aucun certificat.</p>}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr><th>Numéro</th><th>Compagnie</th><th>Type</th><th>Émis le</th><th>Statut</th></tr>
          </thead>
          <tbody>
            {donnees.elements.map((c) => (
              <tr key={c.id}>
                <td><Link to={`/agrement/certificats/${c.id}`}>{c.numero}</Link></td>
                <td><Link to={`/agrement/compagnies/${c.compagnieId}`}>{c.raisonSociale}</Link></td>
                <td>{c.typeLibelle}</td>
                <td>{dateFr(c.dateEmission)}</td>
                <td><PastilleCertificat statut={c.statut} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => aller(page - 1)}>Précédente</button>
          <span>Page {page + 1} sur {donnees.pages}</span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => aller(page + 1)}>Suivante</button>
        </div>
      )}
    </section>
  )

  function aller(p: number) {
    const n = new URLSearchParams(params)
    n.set('page', String(p))
    setParams(n)
  }
}
