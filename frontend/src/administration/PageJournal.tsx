import { useState } from 'react'
import { useAuth } from '../auth/useAuth.ts'
import { dateHeureFr, useDonnees } from '../composants/outils.ts'

interface Ligne {
  id: number
  horodatage: string
  utilisateurId: number | null
  identifiant: string | null
  adresseIp: string | null
  module: string
  action: string
  entiteType: string | null
  entiteId: string | null
  resume: string
  valeursAvant: string | null
  valeursApres: string | null
  resultat: 'SUCCES' | 'ECHEC'
}

const ACTIONS: Record<string, string> = {
  CONNEXION: 'Connexion',
  ECHEC_CONNEXION: 'Échec de connexion',
  DECONNEXION: 'Déconnexion',
  CREATION: 'Création',
  MODIFICATION: 'Modification',
  DESACTIVATION: 'Désactivation',
  ATTRIBUTION_ROLE: 'Attribution de rôle',
  RETRAIT_ROLE: 'Retrait de rôle',
  CONSULTATION_SENSIBLE: 'Consultation sensible',
  EXPORT: 'Export',
  IMPRESSION: 'Impression',
  REIMPRESSION: 'Réimpression',
  ANNULATION: 'Annulation',
  DEBUT_APERCU: 'Début d\'aperçu (voir comme)',
  FIN_APERCU: 'Fin d\'aperçu (voir comme)',
}

const MODULES = ['SOCLE', 'AGREMENT', 'STOCK', 'VEHICULES', 'PATRIMOINE', 'RH', 'ARCHIVES']

/** Journal d'audit : recherche par utilisateur, module, objet, action et période, export (SOC-10). */
export default function PageJournal() {
  const { aPermission } = useAuth()
  const [identifiant, setIdentifiant] = useState('')
  const [module, setModule] = useState('')
  const [action, setAction] = useState('')
  const [entiteId, setEntiteId] = useState('')
  const [du, setDu] = useState('')
  const [au, setAu] = useState('')
  const [echecs, setEchecs] = useState(false)
  const [page, setPage] = useState(0)
  const [detail, setDetail] = useState<number | null>(null)

  const criteres = new URLSearchParams()
  if (identifiant.trim()) criteres.set('identifiant', identifiant.trim())
  if (module) criteres.set('module', module)
  if (action) criteres.set('action', action)
  if (entiteId.trim()) criteres.set('entiteId', entiteId.trim())
  if (du) criteres.set('du', du)
  if (au) criteres.set('au', au)
  if (echecs) criteres.set('echecs', 'true')
  const recherche = new URLSearchParams(criteres)
  recherche.set('page', String(page))
  const { donnees, erreur } = useDonnees<{ lignes: Ligne[]; total: number; page: number; taille: number }>(
    `/api/journal?${recherche}`,
  )
  const pages = donnees ? Math.ceil(donnees.total / donnees.taille) : 0
  const changer = (f: (v: string) => void) => (v: string) => {
    f(v)
    setPage(0)
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Journal d'audit</h1>
        {aPermission('SOCLE_AUDIT_EXPORTER') && (
          <a className="bouton" href={`/api/journal/export?${criteres}`} download>
            Exporter (CSV)
          </a>
        )}
      </div>
      <div className="filtres">
        <label>
          Identifiant
          <input value={identifiant} onChange={(e) => changer(setIdentifiant)(e.target.value)} />
        </label>
        <label>
          Module
          <select value={module} onChange={(e) => changer(setModule)(e.target.value)}>
            <option value="">Tous</option>
            {MODULES.map((m) => (
              <option key={m}>{m}</option>
            ))}
          </select>
        </label>
        <label>
          Action
          <select value={action} onChange={(e) => changer(setAction)(e.target.value)}>
            <option value="">Toutes</option>
            {Object.entries(ACTIONS).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </label>
        <label>
          N° d'objet
          <input value={entiteId} onChange={(e) => changer(setEntiteId)(e.target.value)} />
        </label>
        <label>
          Du
          <input type="date" value={du} onChange={(e) => changer(setDu)(e.target.value)} />
        </label>
        <label>
          Au
          <input type="date" value={au} onChange={(e) => changer(setAu)(e.target.value)} />
        </label>
        <label className="case">
          <input type="checkbox" checked={echecs} onChange={(e) => {
            setEchecs(e.target.checked)
            setPage(0)
          }} />
          Échecs seulement
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <table className="tableau">
        <thead>
          <tr>
            <th>Date et heure</th>
            <th>Utilisateur</th>
            <th>Action</th>
            <th>Résumé</th>
            <th>Poste</th>
          </tr>
        </thead>
        <tbody>
          {donnees?.lignes.map((l) => (
            <tr key={l.id} className={l.resultat === 'ECHEC' ? 'ligne-echec' : ''}>
              <td>{dateHeureFr(l.horodatage)}</td>
              <td>{l.identifiant}</td>
              <td>
                {ACTIONS[l.action] ?? l.action}
                <div className="discret">{l.module}</div>
              </td>
              <td>
                {l.resume}
                {(l.valeursAvant || l.valeursApres) && (
                  <button className="lien" onClick={() => setDetail(detail === l.id ? null : l.id)}>
                    {detail === l.id ? 'Masquer' : 'Détail'}
                  </button>
                )}
                {detail === l.id && (
                  <pre className="detail-json">
                    {l.valeursAvant && `Avant : ${l.valeursAvant}\n`}
                    {l.valeursApres && `Après : ${l.valeursApres}`}
                  </pre>
                )}
              </td>
              <td>{l.adresseIp}</td>
            </tr>
          ))}
          {donnees && donnees.lignes.length === 0 && (
            <tr>
              <td colSpan={5} className="discret">
                Aucune ligne ne correspond.
              </td>
            </tr>
          )}
        </tbody>
      </table>
      {pages > 1 && (
        <div className="pagination">
          <button className="secondaire" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Précédent
          </button>
          <span>
            Page {page + 1} sur {pages} · {donnees?.total} lignes
          </span>
          <button className="secondaire" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>
            Suivant
          </button>
        </div>
      )}
    </section>
  )
}
