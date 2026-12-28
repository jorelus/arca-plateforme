import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import ReceptionObjet from '../composants/ReceptionObjet.tsx'
import { useReceptions } from '../composants/receptions.ts'
import { LIBELLES_ETAPE, LIBELLES_STATUT_DEMANDE, type DemandeDetail } from './types.ts'

type Action = 'refus' | 'cloture' | 'annulation' | 'service' | null

/** Fiche d'une demande : articles, historique et actions permises à l'agent connecté. */
export default function PageDemande() {
  const { id } = useParams()
  const { donnees: d, erreur, recharger } = useDonnees<DemandeDetail>(`/api/stock/demandes/${id}`)
  const receptions = useReceptions('services', d?.etapes.filter((e) => e.nature === 'SERVICE').map((e) => e.id))
  // Service qui vient d'être enregistré : la personne est là, on la fait signer tout de suite.
  const [aFaireSigner, setAFaireSigner] = useState<number | null>(null)
  const [action, setAction] = useState<Action>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!d) return <p className="chargement">Chargement…</p>

  // Valide l'étape en cours, puis recharge la demande.
  const valider = async () => {
    setErreurAction(null)
    try {
      await api.post(`/api/stock/demandes/${id}/validation`)
      recharger()
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }
  const termine = () => {
    setAction(null)
    recharger()
  }

  return (
    <section>
      <p>
        <Link to="/stock/demandes">← Demandes</Link>
      </p>
      <div className="titre-page">
        <h1>Demande de fournitures n° {d.demande.id}</h1>
        <span className="pastille">{LIBELLES_STATUT_DEMANDE[d.demande.statut]}</span>
      </div>
      <dl className="fiche">
        <dt>Service demandeur</dt>
        <dd>{d.demande.direction}</dd>
        <dt>Demandeur</dt>
        <dd>{d.demande.demandeur}</dd>
        <dt>Magasin</dt>
        <dd>{d.magasin}</dd>
        {d.demande.objet && (
          <>
            <dt>Objet</dt>
            <dd>{d.demande.objet}</dd>
          </>
        )}
      </dl>

      <div className="barre-actions">
        {d.actions.valider && <button onClick={valider}>Valider</button>}
        {d.actions.refuser && <button className="secondaire" onClick={() => setAction('refus')}>Refuser</button>}
        {d.actions.servir && <button onClick={() => setAction('service')}>Servir</button>}
        {d.actions.cloturer && <button className="secondaire" onClick={() => setAction('cloture')}>Clore</button>}
        {d.actions.annuler && <button className="secondaire" onClick={() => setAction('annulation')}>Annuler la demande</button>}
      </div>
      {erreurAction && <p className="alerte alerte-erreur" role="alert">{erreurAction}</p>}

      <h2>Articles</h2>
      <table className="tableau">
        <thead>
          <tr>
            <th>Article</th>
            <th>Demandé</th>
            <th>Servi</th>
            <th>Reste</th>
          </tr>
        </thead>
        <tbody>
          {d.lignes.map((l) => (
            <tr key={l.id}>
              <td>
                {l.libelle} <span className="discret">{l.code}</span>
              </td>
              <td>{l.quantiteDemandee} {l.unite}</td>
              <td>{l.quantiteServie}</td>
              <td>{l.reste}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <h2>Historique</h2>
      <ol>
        {d.etapes.map((e, i) => (
          <li key={i}>
            <strong>{LIBELLES_ETAPE[e.nature] ?? e.nature}</strong> — {e.auteur}, {dateHeureFr(e.date)}
            {e.commentaire && <div className="discret">{e.commentaire}</div>}
            {e.nature === 'SERVICE' && (
              <ReceptionObjet objet="services" etat={receptions.etat(e.id)} ouvrir={e.id === aFaireSigner} onFait={receptions.recharger} />
            )}
          </li>
        ))}
      </ol>

      {action === 'service' && <Service demande={d} onFermer={() => setAction(null)} onFait={(r) => {
        setAFaireSigner(r.etapes.findLast((e) => e.nature === 'SERVICE')?.id ?? null)
        termine()
      }} />}
      {(action === 'refus' || action === 'cloture' || action === 'annulation') && (
        <Motif
          titre={action === 'refus' ? 'Refuser la demande' : action === 'cloture' ? 'Clore la demande' : 'Annuler la demande'}
          aide={
            action === 'cloture'
              ? 'Le reste ne sera pas servi. Le demandeur sera prévenu.'
              : action === 'refus'
                ? 'Le demandeur sera prévenu avec ce motif.'
                : undefined
          }
          obligatoire={action !== 'annulation'}
          url={`/api/stock/demandes/${id}/${action}`}
          onFermer={() => setAction(null)}
          onFait={termine}
        />
      )}
    </section>
  )
}

/** Petite fenêtre qui demande un motif avant une action. */
function Motif({
  titre,
  aide,
  obligatoire,
  url,
  onFermer,
  onFait,
}: {
  titre: string
  aide?: string
  obligatoire: boolean
  url: string
  onFermer: () => void
  onFait: () => void
}) {
  const [texte, setTexte] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post(url, { texte })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        {aide && <p className="aide">{aide}</p>}
        <label>
          Motif{obligatoire ? '' : ' (facultatif)'}
          <textarea value={texte} onChange={(e) => setTexte(e.target.value)} rows={3} required={obligatoire} maxLength={500} />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Retour</button>
          <button type="submit">Confirmer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Service de la demande : quantité remise pour chaque article qui reste à servir. */
function Service({ demande, onFermer, onFait }: { demande: DemandeDetail; onFermer: () => void; onFait: (d: DemandeDetail) => void }) {
  const aServir = demande.lignes.filter((l) => l.reste > 0)
  const [quantites, setQuantites] = useState<Record<number, string>>(
    Object.fromEntries(aServir.map((l) => [l.id, String(l.reste)])),
  )
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      const servie = await api.post<DemandeDetail>(`/api/stock/demandes/${demande.demande.id}/service`, {
        lignes: aServir.map((l) => ({ ligneId: l.id, quantite: Number(quantites[l.id] || 0) })),
      })
      onFait(servie)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={`Servir la demande n° ${demande.demande.id}`} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <p className="aide">
          Servez tout ou partie. Le reste pourra être servi plus tard, ou la demande close.
        </p>
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Reste à servir</th>
              <th>Servi maintenant</th>
            </tr>
          </thead>
          <tbody>
            {aServir.map((l) => (
              <tr key={l.id}>
                <td>{l.libelle}</td>
                <td>{l.reste} {l.unite}</td>
                <td>
                  <input
                    type="number"
                    min={0}
                    max={l.reste}
                    aria-label={`Quantité servie de ${l.libelle}`}
                    value={quantites[l.id]}
                    onChange={(e) => setQuantites({ ...quantites, [l.id]: e.target.value })}
                  />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Retour</button>
          <button type="submit">Enregistrer la sortie</button>
        </div>
      </form>
    </Dialogue>
  )
}
