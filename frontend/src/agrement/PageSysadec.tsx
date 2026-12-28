import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import type { EcartSysadec, ImportSysadec, PageVue, TypeCompagnie } from './types.ts'

const NATURES = { NOUVELLE: 'Nouvelle compagnie', CHANGEMENT: 'Changement', DISPARUE: 'Inactive ou disparue' }
const CHAMPS: Record<string, string> = {
  raison_sociale: 'Raison sociale', sigle: 'Sigle', type: 'Type', identifiant_legal: 'Identifiant légal',
  adresse: 'Adresse', telephone: 'Téléphone', courriel: 'Courriel',
}

/**
 * Reprise des compagnies depuis SYSADEC (CER-01) : imports et écarts. Rien n'entre au registre sans
 * l'accord de l'agent.
 */
export default function PageSysadec() {
  const [params, setParams] = useSearchParams()
  const statut = params.get('statut') ?? 'EN_ATTENTE'
  const imports = useDonnees<{ source: string; imports: ImportSysadec[] }>('/api/agrement/sysadec/imports')
  const ecarts = useDonnees<PageVue<EcartSysadec>>(`/api/agrement/sysadec/ecarts?statut=${statut}&taille=200`)
  const { donnees: types } = useDonnees<TypeCompagnie[]>('/api/agrement/types')
  const [choix, setChoix] = useState<Set<number>>(new Set())
  const [typesChoisis, setTypesChoisis] = useState<Record<number, string>>({})
  const [message, setMessage] = useState<string | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  const recharger = () => {
    imports.recharger()
    ecarts.recharger()
    setChoix(new Set())
  }

  // Exécute une action, affiche son résultat et recharge la liste.
  const agir = async (action: () => Promise<string>) => {
    setErreur(null)
    setMessage(null)
    setEnCours(true)
    try {
      setMessage(await action())
      recharger()
    } catch (e) {
      setErreur(messageErreur(e))
    } finally {
      setEnCours(false)
    }
  }

  const lancer = () => agir(async () => {
    const lot = await api.post<ImportSysadec>('/api/agrement/sysadec/imports')
    return lot.statut === 'ECHEC' ? `Import en échec : ${lot.message}`
      : `${lot.lues} compagnies lues : ${lot.nouveautes} nouvelle(s), ${lot.changements} changement(s), ${lot.disparues} disparue(s).`
  })

  const accepter = (e: EcartSysadec, rattacherA?: number) => agir(async () => {
    const typeId = typesChoisis[e.id]
    await api.post(`/api/agrement/sysadec/ecarts/${e.id}/acceptation`, {
      typeId: typeId ? Number(typeId) : null, rattacherA: rattacherA ?? null, version: e.version,
    })
    return 'Écart accepté : le registre est à jour.'
  })

  // Rejette un écart, après saisie d'un motif.
  const rejeter = (e: EcartSysadec) => {
    const motif = window.prompt('Motif du rejet')
    if (!motif) return
    agir(async () => {
      await api.post(`/api/agrement/sysadec/ecarts/${e.id}/rejet`, { motif, version: e.version })
      return 'Écart rejeté.'
    })
  }

  const accepterGroupe = () => agir(async () => {
    const r = await api.post<{ acceptes: number; refus: Record<string, string> }>(
      '/api/agrement/sysadec/ecarts/acceptation-groupee', { ids: [...choix] })
    const refus = Object.values(r.refus)
    return `${r.acceptes} fiche(s) créée(s), à contrôler une par une.` + (refus.length ? ` ${refus.length} refus : ${refus.join(' ; ')}` : '')
  })

  const nouveautes = ecarts.donnees?.elements.filter((e) => e.nature === 'NOUVELLE') ?? []

  return (
    <section>
      <div className="titre-page">
        <h1>Reprise SYSADEC</h1>
        <button onClick={lancer} disabled={enCours}>Lancer l'import maintenant</button>
      </div>
      <p className="aide">
        Source : {imports.donnees?.source ?? '…'}. L'import passe aussi chaque nuit. Les nouveautés et les changements
        n'entrent au registre qu'après votre accord ; une compagnie inactive n'est jamais retirée automatiquement.
      </p>
      {message && <p className="alerte alerte-info" role="status">{message}</p>}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}

      <div className="barre-actions" role="tablist">
        {(['EN_ATTENTE', 'ACCEPTE', 'REJETE'] as const).map((s) => (
          <button key={s} role="tab" aria-selected={s === statut} className={s === statut ? '' : 'secondaire'}
            onClick={() => setParams({ statut: s })}>
            {s === 'EN_ATTENTE' ? 'À examiner' : s === 'ACCEPTE' ? 'Acceptés' : 'Rejetés'}
          </button>
        ))}
        {statut === 'EN_ATTENTE' && nouveautes.length > 0 && (
          <button className="secondaire" disabled={choix.size === 0 || enCours} onClick={accepterGroupe}>
            Accepter les nouveautés cochées ({choix.size})
          </button>
        )}
      </div>

      {ecarts.erreur && <p className="alerte alerte-erreur">{ecarts.erreur}</p>}
      {ecarts.donnees && ecarts.donnees.elements.length === 0 && <p className="discret">Aucun écart.</p>}
      {ecarts.donnees && ecarts.donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              {statut === 'EN_ATTENTE' && <th aria-label="Choisir"></th>}
              <th>Compagnie</th><th>Écart</th><th>Détail</th><th>{statut === 'EN_ATTENTE' ? 'Décision' : 'Traité le'}</th>
            </tr>
          </thead>
          <tbody>
            {ecarts.donnees.elements.map((e) => {
              const homonyme = e.differences?.fiche_du_meme_nom as number | null | undefined
              const typeReconnu = e.differences?.type_reconnu as string | null | undefined
              return (
                <tr key={e.id}>
                  {statut === 'EN_ATTENTE' && (
                    <td>
                      {e.nature === 'NOUVELLE' && (
                        <input type="checkbox" aria-label={`Choisir ${String(e.donnees.raison_sociale)}`} checked={choix.has(e.id)}
                          onChange={(ev) => {
                            const n = new Set(choix)
                            if (ev.target.checked) n.add(e.id)
                            else n.delete(e.id)
                            setChoix(n)
                          }} />
                      )}
                    </td>
                  )}
                  <td>
                    {e.compagnieId ? <Link to={`/agrement/compagnies/${e.compagnieId}`}>{String(e.donnees.raison_sociale)}</Link>
                      : String(e.donnees.raison_sociale)}
                    <div className="discret">SYSADEC {e.sysadecId}</div>
                  </td>
                  <td>{NATURES[e.nature]}</td>
                  <td>
                    {e.nature === 'CHANGEMENT' && e.differences && (
                      <ul>
                        {Object.entries(e.differences).map(([champ, v]) => {
                          const d = v as { registre: string | null; sysadec: string }
                          return <li key={champ}>{CHAMPS[champ] ?? champ} : « {d.registre ?? '—'} » → « {d.sysadec} »</li>
                        })}
                      </ul>
                    )}
                    {e.nature === 'NOUVELLE' && (
                      <>
                        {homonyme && <div className="alerte alerte-attention">Une fiche du même nom existe déjà : <Link to={`/agrement/compagnies/${homonyme}`}>voir</Link>.</div>}
                        {!typeReconnu && statut === 'EN_ATTENTE' && (
                          <label>
                            Type (non reconnu : « {String(e.donnees.type ?? '')} »)
                            <select value={typesChoisis[e.id] ?? ''} onChange={(ev) => setTypesChoisis({ ...typesChoisis, [e.id]: ev.target.value })}>
                              <option value="">— Choisir —</option>
                              {types?.filter((t) => t.actif).map((t) => <option key={t.id} value={t.id}>{t.libelle}</option>)}
                            </select>
                          </label>
                        )}
                      </>
                    )}
                    {e.nature === 'DISPARUE' && <span>{String(e.differences?.motif ?? '')}. Un retrait s'enregistre sur la fiche, avec sa décision.</span>}
                    {e.motif && <div className="discret">Motif : {e.motif}</div>}
                  </td>
                  <td>
                    {statut === 'EN_ATTENTE' ? (
                      <div className="actions-ligne">
                        {homonyme ? (
                          <button disabled={enCours} onClick={() => accepter(e, homonyme)}>Rattacher à la fiche</button>
                        ) : (
                          <button disabled={enCours} onClick={() => accepter(e)}>{e.nature === 'DISPARUE' ? 'Pris en compte' : 'Accepter'}</button>
                        )}
                        <button className="secondaire" disabled={enCours} onClick={() => rejeter(e)}>Rejeter</button>
                      </div>
                    ) : dateHeureFr(e.traiteLe)}
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}

      <h2>Derniers imports</h2>
      {imports.donnees && imports.donnees.imports.length === 0 && <p className="discret">Aucun import pour l'instant.</p>}
      {imports.donnees && imports.donnees.imports.length > 0 && (
        <table className="tableau">
          <thead><tr><th>Début</th><th>Résultat</th><th>Lues</th><th>Nouvelles</th><th>Changements</th><th>Disparues</th></tr></thead>
          <tbody>
            {imports.donnees.imports.map((i) => (
              <tr key={i.id}>
                <td>{dateHeureFr(i.debut)}</td>
                <td>{i.statut === 'REUSSI' ? 'Réussi' : i.statut === 'ECHEC' ? `Échec : ${i.message}` : 'En cours'}</td>
                <td>{i.lues}</td><td>{i.nouveautes}</td><td>{i.changements}</td><td>{i.disparues}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
