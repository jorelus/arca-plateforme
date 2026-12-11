import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'

export interface Changement {
  champ: string
  actuel: unknown
  demande: unknown
}
export interface DemandeModificationVue {
  id: number
  agentId: number
  agent: string
  matricule: string
  nature: 'DOSSIER' | 'PERIODE'
  motif: string | null
  statut: 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE'
  demandeePar: string | null
  demandeeLe: string
  decideePar: string | null
  decideeLe: string | null
  motifRefus: string | null
  changements: Changement[]
}

/** Noms lisibles des champs d'une saisie de dossier ou de période. */
const CHAMPS: Record<string, string> = {
  matricule: 'Matricule',
  nom: 'Nom',
  prenom: 'Prénom',
  sexe: 'Sexe',
  dateNaissance: 'Date de naissance',
  lieuNaissance: 'Lieu de naissance (étranger)',
  communeNaissanceId: 'Commune de naissance',
  nif: 'NIF',
  ninu: 'NINU',
  etatCivil: 'État civil',
  telephone: 'Téléphone',
  courriel: 'Courriel',
  adresse: 'Adresse',
  personneAPrevenir: 'Personne à prévenir',
  telephoneUrgence: "Téléphone d'urgence",
  poste: 'Poste',
  directionId: 'Affectation',
  statutEmploi: "Statut d'emploi",
  dateEntree: "Date d'entrée",
  niveauEtude: "Niveau d'étude",
  diplome: 'Diplôme',
  congeAnnuelContrat: 'Congé annuel du contrat',
  banqueCode: 'Banque',
  numeroCompte: 'Numéro de compte',
  dateDebut: 'Début',
  dateFin: 'Fin',
  acte: 'Acte',
  observations: 'Observations',
}
const STATUTS = { EN_ATTENTE: 'En attente', ACCEPTEE: 'Acceptée', REFUSEE: 'Refusée' }

const valeur = (v: unknown) => (v === null || v === undefined || v === '' ? '—' : String(v))

function TableChangements({ changements }: { changements: Changement[] }) {
  if (changements.length === 0) return <p className="discret">Aucun changement par rapport au dossier actuel.</p>
  return (
    <table className="tableau">
      <thead>
        <tr>
          <th>Champ</th>
          <th>Actuel</th>
          <th>Demandé</th>
        </tr>
      </thead>
      <tbody>
        {changements.map((c) => (
          <tr key={c.champ}>
            <td>{CHAMPS[c.champ] ?? c.champ}</td>
            <td>{valeur(c.actuel)}</td>
            <td>
              <strong>{valeur(c.demande)}</strong>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Demandes de modification d'un dossier, sur sa fiche. */
export function DemandesDuDossier({ agentId, version }: { agentId: number; version: number }) {
  const { donnees } = useDonnees<DemandeModificationVue[]>(`/api/rh/agents/${agentId}/demandes-modification?v=${version}`)
  if (!donnees || donnees.length === 0) return null
  return (
    <section>
      <h2>Demandes de modification</h2>
      <table className="tableau">
        <thead>
          <tr>
            <th>Demandée le</th>
            <th>Par</th>
            <th>Objet</th>
            <th>Statut</th>
          </tr>
        </thead>
        <tbody>
          {donnees.map((d) => (
            <tr key={d.id}>
              <td>{dateHeureFr(d.demandeeLe)}</td>
              <td>{d.demandeePar}</td>
              <td>{d.nature === 'DOSSIER' ? "Fiche d'identité" : 'Période de service'}</td>
              <td>
                {STATUTS[d.statut]}
                {d.decideePar && ` par ${d.decideePar}`}
                {d.motifRefus && ` : ${d.motifRefus}`}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}

/** File des demandes à trancher (DRH et chefs de service RH). */
export default function PageModifications() {
  const { donnees, erreur, recharger } = useDonnees<DemandeModificationVue[]>('/api/rh/demandes-modification')
  const [refus, setRefus] = useState<DemandeModificationVue | null>(null)
  const [motif, setMotif] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)

  const decider = async (d: DemandeModificationVue, accepter: boolean, motifRefus?: string) => {
    setEchec(null)
    try {
      await api.post(`/api/rh/demandes-modification/${d.id}/decision`, { accepter, motifRefus: motifRefus ?? null })
      setMessage(accepter ? `Modification appliquée au dossier de ${d.agent}.` : `Demande refusée pour ${d.agent}.`)
      setRefus(null)
      setMotif('')
      recharger()
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Modifications à valider</h1>
      </div>
      <p className="aide">
        Demandes des gestionnaires RH. Une modification n'est appliquée au dossier qu'après votre accord.
      </p>
      {message && <p className="alerte alerte-info">{message}</p>}
      {(erreur || echec) && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur ?? echec}
        </p>
      )}
      {donnees && donnees.length === 0 && <p className="discret">Aucune demande en attente.</p>}
      {donnees?.map((d) => (
        <article key={d.id} className="tdb-bloc" style={{ marginBottom: 12 }}>
          <h2>
            <Link to={`/rh/personnel/${d.agentId}`}>{d.agent}</Link>{' '}
            <span className="discret">
              ({d.matricule}) · {d.nature === 'DOSSIER' ? "fiche d'identité" : 'période de service'}
            </span>
          </h2>
          <p className="aide">
            Demandée par {d.demandeePar} le {dateHeureFr(d.demandeeLe)}
            {d.motif && ` : ${d.motif}`}
          </p>
          <TableChangements changements={d.changements} />
          <div className="actions">
            <button className="secondaire" onClick={() => setRefus(d)}>
              Refuser
            </button>
            <button onClick={() => decider(d, true)}>Accepter et appliquer</button>
          </div>
        </article>
      ))}
      {refus && (
        <Dialogue titre={`Refuser la demande pour ${refus.agent}`} onFermer={() => setRefus(null)}>
          <label>
            Motif du refus
            <textarea value={motif} maxLength={500} onChange={(e) => setMotif(e.target.value)} />
          </label>
          <div className="actions">
            <button className="secondaire" onClick={() => setRefus(null)}>
              Annuler
            </button>
            <button disabled={motif.trim() === ''} onClick={() => decider(refus, false, motif.trim())}>
              Refuser la demande
            </button>
          </div>
        </Dialogue>
      )}
    </section>
  )
}
