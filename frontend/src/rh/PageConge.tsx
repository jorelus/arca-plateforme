import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { LIBELLES_HISTORIQUE, LIBELLES_STATUT_CONGE, type Avis, type DemandeDetail } from './types.ts'

const TITRES_TRAITEMENT = {
  AVIS: 'Donner votre avis',
  CONTROLE: 'Contrôle de la DRH',
  DECISION: 'Décision de la Direction générale',
}

/** Une demande de congé : la fiche, l'historique du circuit et ce que l'agent connecté peut y faire. */
export default function PageConge() {
  const { id } = useParams()
  const { donnees: charge, erreur } = useDonnees<DemandeDetail>(`/api/rh/conges/${id}`)
  const [modifie, setModifie] = useState<DemandeDetail | null>(null)
  const [fenetre, setFenetre] = useState<'traiter' | 'annuler' | null>(null)
  const d = modifie && String(modifie.demande.id) === id ? modifie : charge

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!d) return <p className="chargement">Chargement…</p>
  const r = d.demande
  const fait = (n: DemandeDetail) => {
    setModifie(n)
    setFenetre(null)
  }

  return (
    <section>
      <p>
        <Link to="/rh/conges">← Congés</Link>
      </p>
      <div className="titre-page">
        <h1>
          {r.type} de {r.agent} <span className="pastille">{LIBELLES_STATUT_CONGE[r.statut]}</span>
        </h1>
        <div className="barre-actions">
          {d.actions.traiter && <button onClick={() => setFenetre('traiter')}>{TITRES_TRAITEMENT[d.actions.traiter]}</button>}
          {d.actions.annuler && (
            <button className="secondaire" onClick={() => setFenetre('annuler')}>
              Annuler la demande
            </button>
          )}
        </div>
      </div>
      <dl className="fiche">
        <dt>Agent</dt>
        <dd>
          {r.agent} (matricule {r.matricule}){r.poste && `, ${r.poste}`}
        </dd>
        <dt>Affectation</dt>
        <dd>{r.direction}</dd>
        <dt>Période</dt>
        <dd>
          du {dateFr(r.dateDebut)} au {dateFr(r.dateFin)}, reprise le {dateFr(r.dateReprise)}
        </dd>
        <dt>Jours ouvrables</dt>
        <dd>{r.joursOuvrables}</dd>
        <dt>Exercice</dt>
        <dd>{r.exercice}</dd>
        {d.solde && (
          <>
            <dt>Solde de l'exercice</dt>
            <dd>
              {d.solde.acquis + d.solde.report} jours autorisés, {d.solde.pris} pris, {d.solde.enAttente} en attente,{' '}
              <strong>{d.solde.restant} restants</strong>
            </dd>
          </>
        )}
        {d.motif && (
          <>
            <dt>Motif</dt>
            <dd>{d.motif}</dd>
          </>
        )}
        <dt>Saisie par</dt>
        <dd>
          {d.saisiePar}
          {r.pourLeCompte && ' pour le compte de l’agent (formulaire papier signé)'}, le {dateHeureFr(r.soumiseLe)}
        </dd>
        {d.pieceJointeId && (
          <>
            <dt>Pièce jointe</dt>
            <dd>
              <a href={`/api/rh/conges/${r.id}/justificatif`}>Ouvrir le justificatif</a>
            </dd>
          </>
        )}
        {d.derogation && (
          <>
            <dt>Dérogation au solde</dt>
            <dd>{d.derogation}</dd>
          </>
        )}
        {r.etapeEnAttente && (
          <>
            <dt>En attente de</dt>
            <dd>{r.etapeEnAttente}</dd>
          </>
        )}
      </dl>

      <h2>Circuit de la demande</h2>
      <table className="tableau">
        <thead>
          <tr>
            <th>Date</th>
            <th>Étape</th>
            <th>Par</th>
            <th>Avis</th>
            <th>Commentaire</th>
          </tr>
        </thead>
        <tbody>
          {d.historique.map((h, i) => (
            <tr key={i}>
              <td>{dateHeureFr(h.date)}</td>
              <td>{h.etape ?? LIBELLES_HISTORIQUE[h.nature] ?? h.nature}</td>
              <td>{h.auteur}</td>
              <td>{h.avis === 'FAVORABLE' ? 'Favorable' : h.avis === 'DEFAVORABLE' ? 'Défavorable' : ''}</td>
              <td>{h.commentaire}</td>
            </tr>
          ))}
        </tbody>
      </table>

      {fenetre === 'traiter' && d.actions.traiter && (
        <Traitement demande={d} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre === 'annuler' && <Annulation demande={d} onFermer={() => setFenetre(null)} onFait={fait} />}
    </section>
  )
}

function Traitement({
  demande,
  onFermer,
  onFait,
}: {
  demande: DemandeDetail
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const nature = demande.actions.traiter!
  const [avis, setAvis] = useState<Avis>('FAVORABLE')
  const [commentaire, setCommentaire] = useState('')
  const [derogation, setDerogation] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const solde = demande.solde
  const depasse = nature === 'CONTROLE' && !!solde && demande.demande.joursOuvrables > solde.restant
  const libelles =
    nature === 'AVIS'
      ? { FAVORABLE: 'Favorable', DEFAVORABLE: 'Défavorable' }
      : { FAVORABLE: nature === 'CONTROLE' ? 'Approuver' : 'Accorder le congé', DEFAVORABLE: 'Refuser' }

  const envoyer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      onFait(
        await api.post<DemandeDetail>(`/api/rh/conges/${demande.demande.id}/traitement`, {
          avis,
          commentaire: commentaire || null,
          derogation: derogation || null,
        }),
      )
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre={TITRES_TRAITEMENT[nature]} onFermer={onFermer}>
      <form onSubmit={envoyer}>
        {nature === 'AVIS' && (
          <p className="aide">Un avis défavorable doit être motivé ; la demande poursuit son circuit.</p>
        )}
        {nature !== 'AVIS' && <p className="aide">Un refus est motivé et clôt la demande.</p>}
        <fieldset>
          {(['FAVORABLE', 'DEFAVORABLE'] as Avis[]).map((a) => (
            <label key={a} className="case">
              <input type="radio" name="avis" checked={avis === a} onChange={() => setAvis(a)} />
              {libelles[a]}
            </label>
          ))}
        </fieldset>
        <label>
          Commentaire{avis === 'DEFAVORABLE' ? ' (obligatoire)' : ''}
          <textarea
            value={commentaire}
            required={avis === 'DEFAVORABLE'}
            onChange={(e) => setCommentaire(e.target.value)}
            maxLength={500}
          />
        </label>
        {nature === 'CONTROLE' && avis === 'FAVORABLE' && (
          <label>
            Dérogation au solde{depasse ? ' (obligatoire : la demande dépasse le solde)' : ' (si la demande dépasse le solde)'}
            <input value={derogation} required={depasse} onChange={(e) => setDerogation(e.target.value)} maxLength={500} />
          </label>
        )}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

function Annulation({
  demande,
  onFermer,
  onFait,
}: {
  demande: DemandeDetail
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const [texte, setTexte] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const accordee = demande.demande.statut === 'ACCORDEE'
  const envoyer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      onFait(await api.post<DemandeDetail>(`/api/rh/conges/${demande.demande.id}/annulation`, { texte: texte || null }))
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Annuler la demande" onFermer={onFermer}>
      <form onSubmit={envoyer}>
        {accordee && <p className="aide">Le congé est déjà accordé : l'annulation doit être motivée.</p>}
        <label>
          Motif{accordee ? '' : ' (facultatif)'}
          <input value={texte} required={accordee} onChange={(e) => setTexte(e.target.value)} maxLength={500} />
        </label>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Retour
          </button>
          <button type="submit">Annuler la demande</button>
        </div>
      </form>
    </Dialogue>
  )
}
