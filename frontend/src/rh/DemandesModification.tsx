import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { montantGourdes } from './formats.ts'
import { LIBELLES_MODE_PAIEMENT, LIBELLES_PERIODICITE, type ModePaiement, type Prime } from './types.ts'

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
  nature: 'DOSSIER' | 'PERIODE' | 'PROCHE' | 'EVENEMENT' | 'SANCTION' | 'FORMATION' | 'PROTECTION' | 'PRET'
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
  dateContrat: 'Date du contrat',
  dateFinContrat: 'Fin du contrat',
  banqueCode: 'Banque',
  numeroCompte: 'Numéro de compte',
  modePaiement: 'Paiement du salaire',
  salaireMensuel: 'Salaire mensuel',
  carteNumero: 'Numéro de la carte de débit',
  carteBanqueCode: 'Banque de la carte',
  carteMontant: 'Montant versé sur la carte',
  primes: 'Primes',
  dateDebut: 'Début',
  dateFin: 'Fin',
  acte: 'Acte',
  observations: 'Observations',
  lien: "Lien avec l'agent",
  aCharge: 'À charge',
  beneficiairePension: 'Bénéficiaire de la pension',
  incapacite: 'Incapacité absolue de travailler',
  type: 'Type',
  dateEffet: "Date d'effet",
  motifDisponibilite: 'Motif de la disponibilité',
  grade: 'Grade ou échelon',
  organisme: 'Organisme',
  dateDecision: 'Date de la décision',
  dateNotification: 'Notifiée le',
  motif: 'Motif de la sanction',
  joursRetenus: 'Jours de traitement retenus',
  autorite: 'Décidée par',
  recours: 'Recours et suite donnée',
  intitule: 'Intitulé',
  lieu: 'Lieu',
  certificatObtenu: 'Certificat obtenu',
  certificat: 'Certificat',
  assureur: 'Assureur',
  montant: 'Montant',
  datePret: 'Date du prêt',
  mensualite: 'Mensualité',
  soldeReleve: 'Solde relevé',
  soldeAu: 'Date du relevé',
  rembourseLe: 'Remboursé le',
  numeroAssurance: "Numéro d'assuré",
  assuranceDebut: 'Assuré depuis le',
  assuranceFin: "Assuré jusqu'au",
  numeroPension: 'Numéro de pension',
  dateRetraitePrevue: 'Date de retraite fixée par la RH',
  moisCotisesAilleurs: 'Mois cotisés dans une autre institution',
  moisSansCotisation: "Mois sans cotisation à l'ARCA",
  retraiteAnticipeeDemandeeLe: "Retraite anticipée demandée par l'agent le",
}
/** Rubrique du dossier visée par la demande. */
const NATURES = {
  DOSSIER: "Fiche d'identité",
  PERIODE: 'Période de service',
  PROCHE: 'Famille',
  EVENEMENT: 'Événement de carrière',
  SANCTION: 'Discipline',
  FORMATION: 'Formation suivie',
  PROTECTION: 'Assurance et retraite',
  PRET: 'Prêt',
}
const STATUTS = { EN_ATTENTE: 'En attente', ACCEPTEE: 'Acceptée', REFUSEE: 'Refusée' }

const MONTANTS = ['salaireMensuel', 'carteMontant', 'montant', 'mensualite', 'soldeReleve']

/** Valeur d'un champ, mise en forme pour la comparaison avant / après. */
function valeur(champ: string, v: unknown): string {
  if (v === null || v === undefined || v === '' || (Array.isArray(v) && v.length === 0)) return '—'
  if (MONTANTS.includes(champ)) return montantGourdes(Number(v))
  if (champ === 'primes') {
    return (v as Prime[])
      .map((p) => `${p.libelle} : ${montantGourdes(Number(p.montant))} (${LIBELLES_PERIODICITE[p.periodicite].toLowerCase()})`)
      .join(' ; ')
  }
  if (champ === 'modePaiement') return LIBELLES_MODE_PAIEMENT[v as ModePaiement] ?? String(v)
  if (typeof v === 'boolean') return v ? 'Oui' : 'Non'
  return String(v)
}

/** Demandes de modification d'un dossier, sur sa fiche. Le validateur y trouve le bouton pour trancher. */
export function DemandesDuDossier({ agentId, version }: { agentId: number; version: number }) {
  const { aPermission } = useAuth()
  const valide = aPermission('RH_MODIFICATION_VALIDER')
  const { donnees } = useDonnees<DemandeModificationVue[]>(
    `/api/rh/agents/${agentId}/demandes-modification?v=${version}`,
  )
  if (!donnees || donnees.length === 0) return null
  const enAttente = donnees.filter((d) => d.statut === 'EN_ATTENTE')
  return (
    <section>
      <h2>Demandes de modification</h2>
      {enAttente.length > 0 && (
        <div className="alerte alerte-attention bandeau-demande">
          <span>
            {enAttente.length > 1 ? `${enAttente.length} demandes attendent` : 'Une demande attend'} l'accord du DRH ou
            d'un chef de service RH. Le dossier n'est pas modifié avant.
          </span>
          {valide && (
            <Link className="bouton" to={`/rh/modifications#demande-${enAttente[0].id}`}>
              Accepter ou refuser
            </Link>
          )}
        </div>
      )}
      <table className="tableau">
        <thead>
          <tr>
            <th>Demandée le</th>
            <th>Par</th>
            <th>Objet</th>
            <th>Changements</th>
            <th>Statut</th>
          </tr>
        </thead>
        <tbody>
          {donnees.map((d) => (
            <tr key={d.id}>
              <td>{dateHeureFr(d.demandeeLe)}</td>
              <td>{d.demandeePar}</td>
              <td>{NATURES[d.nature]}</td>
              <td>
                {d.changements.length > 0 ? (
                  d.changements.map((c) => (
                    <div key={c.champ}>
                      {CHAMPS[c.champ] ?? c.champ} : <span className="discret">{valeur(c.champ, c.actuel)}</span> →{' '}
                      <strong>{valeur(c.champ, c.demande)}</strong>
                    </div>
                  ))
                ) : (
                  <span className="discret">—</span>
                )}
              </td>
              <td>
                {d.statut === 'EN_ATTENTE' ? (
                  valide ? (
                    <Link to={`/rh/modifications#demande-${d.id}`}>En attente : accepter ou refuser</Link>
                  ) : (
                    <span className="pastille pastille-attente">En attente de validation</span>
                  )
                ) : (
                  <>
                    {STATUTS[d.statut]}
                    {d.decideePar && ` par ${d.decideePar}`}
                    {d.motifRefus && ` : ${d.motifRefus}`}
                  </>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}

/** Champs qui ne vont pas l'un sans l'autre : cocher l'un coche l'autre. */
const LIES: string[][] = [
  ['communeNaissanceId', 'lieuNaissance'],
  ['modePaiement', 'banqueCode', 'numeroCompte'],
]
/** Champs qui changent ensemble : accepter ou écarter l'un vaut pour tout le groupe. */
const avecLies = (champ: string) => LIES.find((g) => g.includes(champ)) ?? [champ]

/** File des demandes à trancher (DRH et chefs de service RH). */
export default function PageModifications() {
  const { donnees, erreur, recharger } = useDonnees<DemandeModificationVue[]>('/api/rh/demandes-modification')
  const [refus, setRefus] = useState<DemandeModificationVue | null>(null)
  const [motif, setMotif] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)
  const [enCours, setEnCours] = useState<number | null>(null)
  // Changements écartés par le validateur, par demande (tout est retenu par défaut).
  const [ecartes, setEcartes] = useState<Record<number, Set<string>>>({})
  // Arrivée depuis la fiche d'un dossier (#demande-12) : la demande visée vient à l'écran.
  const { hash } = useLocation()
  useEffect(() => {
    if (!donnees || !hash) return
    document.getElementById(hash.slice(1))?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  }, [donnees, hash])

  // Écarte ou reprend un changement, avec les champs qui lui sont liés.
  const basculer = (d: DemandeModificationVue, champ: string) =>
    setEcartes((e) => {
      const actuel = new Set(e[d.id] ?? [])
      const groupe = avecLies(champ)
      if (actuel.has(champ)) groupe.forEach((c) => actuel.delete(c))
      else groupe.forEach((c) => actuel.add(c))
      return { ...e, [d.id]: actuel }
    })

  // Envoie la décision ; une acceptation partielle ne transmet que les champs retenus.
  const decider = async (d: DemandeModificationVue, accepter: boolean, motifRefus?: string) => {
    setEchec(null)
    setEnCours(d.id)
    const exclus = ecartes[d.id] ?? new Set<string>()
    const retenus = d.changements.map((c) => c.champ).filter((c) => !exclus.has(c))
    try {
      await api.post(`/api/rh/demandes-modification/${d.id}/decision`, {
        accepter,
        motifRefus: motifRefus ?? null,
        // Tous retenus : acceptation complète ; sinon seuls les champs cochés sont appliqués.
        champs: accepter && exclus.size > 0 ? retenus : null,
      })
      setMessage(
        accepter
          ? exclus.size > 0
            ? `${retenus.length} changement${retenus.length > 1 ? 's' : ''} appliqué${retenus.length > 1 ? 's' : ''} au dossier de ${d.agent}.`
            : `Modification appliquée au dossier de ${d.agent}.`
          : `Demande refusée pour ${d.agent}.`,
      )
      setRefus(null)
      setMotif('')
      recharger()
    } catch (ex) {
      setEchec(messageErreur(ex))
    } finally {
      setEnCours(null)
    }
  }

  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Modifications à valider</h1>
          <p className="discret sous-titre">
            Demandes des gestionnaires RH. Rien n'est appliqué au dossier avant votre accord, et vous n'avez rien à
            ressaisir : décochez seulement ce que vous n'acceptez pas.
          </p>
        </div>
        {donnees && donnees.length > 0 && (
          <span className="pastille pastille-attente">{donnees.length} en attente</span>
        )}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {(erreur || echec) && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur ?? echec}
        </p>
      )}
      {donnees && donnees.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune demande en attente.</strong>
          <span className="discret">
            Les nouvelles demandes des gestionnaires RH apparaîtront ici et vous serez notifié.
          </span>
        </div>
      )}
      {donnees?.map((d) => {
        const exclus = ecartes[d.id] ?? new Set<string>()
        const nbRetenus = d.changements.filter((c) => !exclus.has(c.champ)).length
        const partielle = exclus.size > 0
        return (
          <article
            key={d.id}
            id={`demande-${d.id}`}
            className={`carte-demande${hash === `#demande-${d.id}` ? ' carte-demande-visee' : ''}`}
            aria-label={`Demande pour ${d.agent}`}
          >
            <header className="carte-demande-entete">
              <div>
                <h2>
                  <Link to={`/rh/personnel/${d.agentId}`}>{d.agent}</Link>{' '}
                  <code className="code-entite">{d.matricule}</code>
                </h2>
                <span className="discret">
                  Demandée par <strong>{d.demandeePar}</strong> le {dateHeureFr(d.demandeeLe)}
                </span>
              </div>
              <span className="pastille">{NATURES[d.nature]}</span>
            </header>
            {d.motif && (
              <blockquote className="motif-demande">
                <span className="discret">Motif</span>
                {d.motif}
              </blockquote>
            )}
            {d.changements.length === 0 ? (
              <p className="discret">Aucun changement par rapport au dossier actuel.</p>
            ) : (
              <table className="tableau tableau-changements">
                <thead>
                  <tr>
                    <th className="colonne-case">Appliquer</th>
                    <th>Champ</th>
                    <th>Valeur actuelle</th>
                    <th>Valeur demandée</th>
                  </tr>
                </thead>
                <tbody>
                  {d.changements.map((c) => {
                    const retenu = !exclus.has(c.champ)
                    const nom = CHAMPS[c.champ] ?? c.champ
                    return (
                      <tr key={c.champ} className={retenu ? '' : 'ligne-ecartee'}>
                        <td className="colonne-case">
                          <input
                            type="checkbox"
                            checked={retenu}
                            aria-label={`Appliquer : ${nom}`}
                            onChange={() => basculer(d, c.champ)}
                          />
                        </td>
                        <td>{nom}</td>
                        <td className="valeur-avant">{valeur(c.champ, c.actuel)}</td>
                        <td className="valeur-apres">
                          <strong>{valeur(c.champ, c.demande)}</strong>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            )}
            <div className="actions">
              <button className="secondaire bouton-danger" onClick={() => setRefus(d)} disabled={enCours === d.id}>
                Refuser
              </button>
              <button onClick={() => decider(d, true)} disabled={enCours === d.id || nbRetenus === 0}>
                {partielle
                  ? `Appliquer ${nbRetenus} changement${nbRetenus > 1 ? 's' : ''} sur ${d.changements.length}`
                  : 'Accepter et appliquer'}
              </button>
            </div>
          </article>
        )
      })}
      {refus && (
        <Dialogue titre={`Refuser la demande pour ${refus.agent}`} onFermer={() => setRefus(null)} agrandissable={false}>
          <Intro icone="alerte" teinte="brique">
            Le gestionnaire recevra ce motif dans sa notification.
          </Intro>
          <label>
            Motif du refus
            <textarea value={motif} maxLength={500} rows={4} onChange={(e) => setMotif(e.target.value)} autoFocus />
          </label>
          <div className="actions">
            <button className="secondaire" onClick={() => setRefus(null)}>
              Annuler
            </button>
            <button
              className="danger"
              disabled={motif.trim() === '' || enCours === refus.id}
              onClick={() => decider(refus, false, motif.trim())}
            >
              Refuser la demande
            </button>
          </div>
        </Dialogue>
      )}
    </section>
  )
}
