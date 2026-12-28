import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import FormulaireCompagnie from './FormulaireCompagnie.tsx'
import { saisieDe, versApi } from './saisie.ts'
import { PastilleCertificat, PastilleCompagnie } from './Pastille.tsx'
import { ouvrirPdf } from './pdf.ts'
import { LIBELLES_DECISION, type FicheCompagnie, type NatureDecision } from './types.ts'

/** Fiche d'une compagnie : identité, décisions, certificats et actions possibles. Ouverture tracée (D-16). */
export default function PageCompagnie() {
  const { id } = useParams()
  const { donnees: fiche, erreur, recharger } = useDonnees<FicheCompagnie>(`/api/agrement/compagnies/${id}`)
  const [dialogue, setDialogue] = useState<'modifier' | 'decision' | 'annuler' | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!fiche) return <p className="chargement">Chargement…</p>
  const c = fiche.compagnie
  // Le serveur dit quelles actions sont permises ; la page n'affiche que celles-là.
  const peut = (a: FicheCompagnie['actions'][number]) => fiche.actions.includes(a)
  const certificats = fiche.complements.certificats ?? []

  // Génère le certificat et ouvre le PDF.
  const generer = async () => {
    setErreurAction(null)
    setMessage(null)
    try {
      const r = await ouvrirPdf('/api/agrement/certificats', { compagnieId: c.id })
      setMessage(`Certificat n° ${r.numero} généré. Imprimez-le pour la signature et le sceau.`)
      recharger()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  // Marque la fiche comme contrôlée.
  const controler = async () => {
    setErreurAction(null)
    try {
      await api.post(`/api/agrement/compagnies/${c.id}/controle`, { version: c.version })
      recharger()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  return (
    <section>
      <p><Link to="/agrement/compagnies">← Compagnies</Link></p>
      <div className="titre-page">
        <h1>{c.raisonSociale}</h1>
        <PastilleCompagnie statut={c.statut} />
      </div>
      {!c.ficheControlee && (
        <p className="alerte alerte-attention">
          Fiche reprise de SYSADEC, à contrôler : vérifiez les doublons et complétez-la avant de générer un certificat.
        </p>
      )}
      <dl className="fiche">
        <dt>Type</dt><dd>{c.typeLibelle}</dd>
        <dt>Sigle</dt><dd>{c.sigle}</dd>
        <dt>Identifiant légal</dt><dd>{c.identifiantLegal}</dd>
        <dt>Représentant légal</dt><dd>{c.representant}</dd>
        <dt>Adresse</dt><dd>{c.adresse}</dd>
        <dt>Téléphone</dt><dd>{c.telephone}</dd>
        <dt>Courriel</dt><dd>{c.courriel}</dd>
        <dt>Identifiant SYSADEC</dt><dd>{c.sysadecId}</dd>
        <dt>Approbation en vigueur</dt>
        <dd>{fiche.approbationEnVigueur ? `n° ${fiche.approbationEnVigueur.reference} du ${dateFr(fiche.approbationEnVigueur.dateDecision)}` : 'Aucune'}</dd>
        {c.motifAnnulation && (<><dt>Motif d'annulation</dt><dd>{c.motifAnnulation}</dd></>)}
      </dl>
      <div className="barre-actions">
        {peut('GENERER_CERTIFICAT') && <button onClick={generer}>Générer le certificat</button>}
        {peut('DECISION') && <button className="secondaire" onClick={() => setDialogue('decision')}>Enregistrer une décision</button>}
        {peut('CONTROLER') && <button className="secondaire" onClick={controler}>Marquer la fiche contrôlée</button>}
        {peut('MODIFIER') && <button className="secondaire" onClick={() => setDialogue('modifier')}>Modifier</button>}
        {peut('ANNULER_FICHE') && <button className="secondaire" onClick={() => setDialogue('annuler')}>Annuler la fiche</button>}
      </div>
      {message && <p className="alerte alerte-succes" role="status">{message}</p>}
      {erreurAction && <p className="alerte alerte-erreur" role="alert">{erreurAction}</p>}

      <h2>Certificats</h2>
      {certificats.length === 0 ? <p className="discret">Aucun certificat.</p> : (
        <table className="tableau">
          <thead><tr><th>Numéro</th><th>Émis le</th><th>Statut</th></tr></thead>
          <tbody>
            {certificats.map((x) => (
              <tr key={x.id}>
                <td><Link to={`/agrement/certificats/${x.id}`}>{x.numero}</Link></td>
                <td>{dateFr(x.dateEmission)}</td>
                <td><PastilleCertificat statut={x.statut} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <h2>Décisions</h2>
      {fiche.decisions.length === 0 ? <p className="discret">Aucune décision enregistrée.</p> : (
        <table className="tableau">
          <thead><tr><th>Date</th><th>Décision</th><th>Référence</th><th>Observations</th><th>Saisie le</th></tr></thead>
          <tbody>
            {fiche.decisions.map((d) => (
              <tr key={d.id}>
                <td>{dateFr(d.dateDecision)}</td>
                <td>{LIBELLES_DECISION[d.nature]}</td>
                <td>{d.reference}</td>
                <td>{d.observations}</td>
                <td>{dateHeureFr(d.creeLe)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {dialogue === 'modifier' && (
        <Dialogue titre="Modifier la fiche" onFermer={() => setDialogue(null)}>
          <FormulaireCompagnie
            initiale={saisieDe(c)}
            avecApprobation={false}
            libelleBouton="Enregistrer"
            onAnnuler={() => setDialogue(null)}
            onEnvoyer={async (s) => {
              await api.put(`/api/agrement/compagnies/${c.id}`, { ...versApi(s), version: c.version })
              setDialogue(null)
              recharger()
            }}
          />
        </Dialogue>
      )}
      {dialogue === 'decision' && (
        <DialogueDecision fiche={fiche} onFermer={() => setDialogue(null)} onFait={() => { setDialogue(null); recharger() }} />
      )}
      {dialogue === 'annuler' && (
        <DialogueMotif
          titre="Annuler la fiche"
          aide="Pour une fiche saisie par erreur. Elle reste au registre, mais son nom redevient disponible."
          bouton="Annuler la fiche"
          onFermer={() => setDialogue(null)}
          onEnvoyer={async (motif) => {
            await api.post(`/api/agrement/compagnies/${c.id}/annulation`, { motif, version: c.version })
            setDialogue(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Natures de décision possibles selon le statut de la compagnie (D-26, B.12). */
function naturesPossibles(fiche: FicheCompagnie): NatureDecision[] {
  switch (fiche.compagnie.statut) {
    case 'AGREEE':
      return fiche.approbationEnVigueur ? ['SUSPENSION', 'RETRAIT'] : ['APPROBATION', 'SUSPENSION', 'RETRAIT']
    case 'SUSPENDUE':
      return ['LEVEE_SUSPENSION', 'RETRAIT']
    case 'RETIREE':
      return ['APPROBATION']
    default:
      return []
  }
}

/**
 * Enregistre une décision (approbation, suspension, levée, retrait) ; seules les décisions possibles sont proposées.
 */
function DialogueDecision({ fiche, onFermer, onFait }: { fiche: FicheCompagnie; onFermer: () => void; onFait: () => void }) {
  const natures = naturesPossibles(fiche)
  const [nature, setNature] = useState<NatureDecision>(natures[0])
  const [reference, setReference] = useState('')
  const [dateDecision, setDateDecision] = useState('')
  const [observations, setObservations] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post(`/api/agrement/compagnies/${fiche.compagnie.id}/decisions`, {
        nature, reference, dateDecision, observations: observations || null,
      })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Enregistrer une décision" onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <p className="aide">
          Décision prise par l'administration, hors de la plateforme. Le certificat en cours suit la décision : suspendu,
          rétabli ou retiré. Le nom de la compagnie reste indisponible après un retrait.
        </p>
        <label>
          Décision
          <select value={nature} onChange={(e) => setNature(e.target.value as NatureDecision)}>
            {natures.map((n) => <option key={n} value={n}>{LIBELLES_DECISION[n]}</option>)}
          </select>
        </label>
        <div className="grille-2">
          <label>
            Référence
            <input value={reference} onChange={(e) => setReference(e.target.value)} required maxLength={100} />
          </label>
          <label>
            Date de la décision
            <input type="date" value={dateDecision} max={aujourdhuiIso()} onChange={(e) => setDateDecision(e.target.value)} required />
          </label>
        </div>
        <label>
          Observations
          <input value={observations} onChange={(e) => setObservations(e.target.value)} maxLength={500} />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer la décision</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Petite fenêtre qui demande un motif avant une action. */
export function DialogueMotif({
  titre, aide, bouton, onFermer, onEnvoyer,
}: {
  titre: string
  aide: string
  bouton: string
  onFermer: () => void
  onEnvoyer: (motif: string) => Promise<void>
}) {
  const [motif, setMotif] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await onEnvoyer(motif)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <p className="aide">{aide}</p>
        <label>
          Motif
          <input value={motif} onChange={(e) => setMotif(e.target.value)} required maxLength={500} autoFocus />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Fermer</button>
          <button type="submit">{bouton}</button>
        </div>
      </form>
    </Dialogue>
  )
}
