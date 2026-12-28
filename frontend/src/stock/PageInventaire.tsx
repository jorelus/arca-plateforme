import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixArticles, { type LigneSaisie } from './ChoixArticles.tsx'
import { ImportFichier } from './PageCatalogue.tsx'
import { LIBELLES_STATUT_INVENTAIRE, type InventaireDetail } from './types.ts'

interface Saisie {
  quantite: string
  justification: string
}

/** Comptage d'un inventaire : saisie ou import, écarts, validation ou abandon. */
export default function PageInventaire() {
  const { id } = useParams()
  const { donnees, erreur, recharger } = useDonnees<InventaireDetail>(`/api/stock/inventaires/${id}`)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p className="chargement">Chargement…</p>
  // Nouvelle clé après chaque rechargement : la saisie repart des valeurs enregistrées.
  const cle = `${donnees.inventaire.statut}-${donnees.comptees}-${donnees.ecarts}-${donnees.lignes.length}`
  return <Comptage key={cle} id={Number(id)} initial={donnees} recharger={recharger} />
}

/** Comptages déjà enregistrés, sous forme de saisie. */
function saisiesDe(d: InventaireDetail): Record<number, Saisie> {
  return Object.fromEntries(d.lignes.map((l) => [l.articleId, {
    quantite: l.quantiteComptee == null ? '' : String(l.quantiteComptee),
    justification: l.justification ?? '',
  }]))
}

/** Saisie des comptages, import d'un fichier, validation ou abandon de l'inventaire. */
function Comptage({ id, initial, recharger }: { id: number; initial: InventaireDetail; recharger: () => void }) {
  const { aPermission } = useAuth()
  const [inv, setInv] = useState<InventaireDetail>(initial)
  const [saisies, setSaisies] = useState<Record<number, Saisie>>(() => saisiesDe(initial))
  const [ajouts, setAjouts] = useState<LigneSaisie[]>([])
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  const [import_, setImport] = useState(false)
  const [abandon, setAbandon] = useState(false)

  const modifiable = inv.inventaire.statut === 'EN_COURS' && aPermission('STOCK_GERER')
  const reprise = inv.inventaire.nature === 'REPRISE'

  // Enregistre les comptages ; renvoie vrai si tout s'est bien passé.
  const enregistrer = async () => {
    setErreurAction(null)
    setMessage(null)
    const comptages = [
      ...inv.lignes.map((l) => ({
        articleId: l.articleId,
        quantiteComptee: saisies[l.articleId]?.quantite === '' ? null : Number(saisies[l.articleId]?.quantite),
        justification: saisies[l.articleId]?.justification || null,
      })),
      ...ajouts.map((a) => ({ articleId: a.article.id, quantiteComptee: Number(a.quantite), justification: null })),
    ]
    try {
      const r = await api.put<InventaireDetail>(`/api/stock/inventaires/${id}/comptages`, comptages)
      setAjouts([])
      setInv(r)
      setSaisies(saisiesDe(r))
      setMessage('Comptages enregistrés.')
      return true
    } catch (ex) {
      setErreurAction(messageErreur(ex))
      return false
    }
  }
  // Enregistre d'abord les comptages, puis valide l'inventaire.
  const valider = async () => {
    if (!(await enregistrer())) return
    try {
      const r = await api.post<InventaireDetail>(`/api/stock/inventaires/${id}/validation`)
      setInv(r)
      setSaisies(saisiesDe(r))
      setMessage('Inventaire validé : les quantités du magasin sont à jour.')
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }

  return (
    <section>
      <p>
        <Link to="/stock/inventaires">← Inventaires</Link>
      </p>
      <div className="titre-page">
        <h1>{reprise ? "Reprise de l'inventaire initial" : 'Inventaire'} n° {inv.inventaire.id}</h1>
        <span className="pastille">{LIBELLES_STATUT_INVENTAIRE[inv.inventaire.statut]}</span>
      </div>
      <p className="discret">
        Ouvert le {dateHeureFr(inv.inventaire.ouvertLe)} · {inv.comptees} article(s) compté(s) sur {inv.lignes.length} ·{' '}
        {inv.ecarts} écart(s)
        {inv.inventaire.motifAbandon && ` · Abandonné : ${inv.inventaire.motifAbandon}`}
      </p>
      {modifiable && (
        <div className="barre-actions">
          <button className="secondaire" onClick={() => setImport(true)}>Importer les comptages</button>
          <button className="secondaire" onClick={enregistrer}>Enregistrer</button>
          <button onClick={valider}>Valider l'inventaire</button>
          <button className="secondaire" onClick={() => setAbandon(true)}>Abandonner</button>
        </div>
      )}
      {message && <p className="alerte alerte-info" role="status">{message}</p>}
      {erreurAction && <p className="alerte alerte-erreur" role="alert">{erreurAction}</p>}
      <table className="tableau">
        <thead>
          <tr>
            <th>Article</th>
            <th>Théorique</th>
            <th>Compté</th>
            <th>Écart</th>
            {!reprise && <th>Justification</th>}
          </tr>
        </thead>
        <tbody>
          {inv.lignes.map((l) => {
            const s = saisies[l.articleId] ?? { quantite: '', justification: '' }
            const ecart = s.quantite === '' ? 0 : Number(s.quantite) - l.quantiteTheorique
            return (
              <tr key={l.articleId} className={ecart !== 0 ? 'ligne-echec' : ''}>
                <td>{l.libelle} <span className="discret">{l.code}</span></td>
                <td>{l.quantiteTheorique} {l.unite}</td>
                <td>
                  {modifiable ? (
                    <input
                      type="number"
                      min={0}
                      aria-label={`Quantité comptée de ${l.libelle}`}
                      value={s.quantite}
                      onChange={(e) => setSaisies({ ...saisies, [l.articleId]: { ...s, quantite: e.target.value } })}
                    />
                  ) : (
                    l.quantiteComptee ?? '—'
                  )}
                </td>
                <td>{ecart > 0 ? `+${ecart}` : ecart}</td>
                {!reprise && (
                  <td>
                    {modifiable ? (
                      <input
                        aria-label={`Justification de ${l.libelle}`}
                        value={s.justification}
                        required={ecart !== 0}
                        onChange={(e) => setSaisies({ ...saisies, [l.articleId]: { ...s, justification: e.target.value } })}
                      />
                    ) : (
                      l.justification
                    )}
                  </td>
                )}
              </tr>
            )
          })}
        </tbody>
      </table>
      {modifiable && <ChoixArticles lignes={ajouts} onChange={setAjouts} />}
      {import_ && (
        <ImportFichier<InventaireDetail>
          titre="Importer les comptages"
          url={`/api/stock/inventaires/${id}/import`}
          aide={
            <>
              Fichier CSV en UTF-8, séparateur « ; », une ligne par article : <code>code;quantité;justification</code>.
              La justification est facultative. Si une ligne est fausse, rien n'est enregistré.
            </>
          }
          onFermer={() => setImport(false)}
          onFait={(r) => {
            setImport(false)
            setInv(r)
            setSaisies(saisiesDe(r))
            setMessage('Comptages importés.')
          }}
        />
      )}
      {abandon && <Abandon id={id} onFermer={() => setAbandon(false)} onFait={() => { setAbandon(false); recharger() }} />}
    </section>
  )
}

/** Abandon de l'inventaire, avec un motif. */
function Abandon({ id, onFermer, onFait }: { id: number; onFermer: () => void; onFait: () => void }) {
  const [texte, setTexte] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.post(`/api/stock/inventaires/${id}/abandon`, { texte })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Abandonner l'inventaire" onFermer={onFermer} agrandissable={false}>
      <form onSubmit={soumettre}>
        <p className="aide">Aucune quantité ne change ; les entrées et les sorties reprennent.</p>
        <label>
          Motif
          <textarea value={texte} onChange={(e) => setTexte(e.target.value)} rows={3} required />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Retour</button>
          <button type="submit">Abandonner</button>
        </div>
      </form>
    </Dialogue>
  )
}
