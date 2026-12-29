import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { CarteFiche, EnteteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { useAuth } from '../auth/useAuth.ts'
import { AbsentsEnMemeTemps } from './CalendrierAbsences.tsx'
import { ProposerRemplacant } from './ChampRemplacant.tsx'
import ChampSignature from './ChampSignature.tsx'
import { DecisionSurPapier, DialogueDecisionPapier } from './DecisionPapier.tsx'
import { InterimDuConge } from './PageInterims.tsx'
import { FormulaireDemande } from './PageConges.tsx'
import { texteChevauchement } from './chevauchement.ts'
import { LIBELLES_HISTORIQUE, LIBELLES_STATUT_CONGE, informationDuDg, type Avis, type DemandeDetail, type StatutConge } from './types.ts'

/** Couleur de la demande selon son état. */
const TEINTE_CONGE: Record<StatutConge, Teinte> = { EN_COURS: 'ambre', ACCORDEE: 'vert', REFUSEE: 'brique', ANNULEE: 'sarcelle' }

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
  const [fenetre, setFenetre] = useState<'traiter' | 'annuler' | 'modifier' | 'supprimer' | 'corriger' | 'reviser' | 'retablir' | 'remplacant' | 'papier' | null>(null)
  const [erreurReserve, setErreurReserve] = useState<string | null>(null)
  const { aPermission } = useAuth()
  const d = modifie && String(modifie.demande.id) === id ? modifie : charge

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!d) return <p className="chargement">Chargement…</p>
  const r = d.demande
  const fait = (n: DemandeDetail) => {
    setModifie(n)
    setFenetre(null)
  }

  // Le DG se réserve la demande, ou laisse aussi signer le DGA qui a sa délégation.
  const reserver = async (oui: boolean) => {
    setErreurReserve(null)
    try {
      fait(await api.post<DemandeDetail>(`/api/rh/conges/${r.id}/reservation`, { reserver: oui }))
    } catch (ex) {
      setErreurReserve(messageErreur(ex))
    }
  }

  const solde = d.solde
  const autorises = solde ? solde.acquis + solde.report : 0
  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/rh/conges">Congés</Link>
        <span>Demande n° {r.id}</span>
      </nav>
      <EnteteFiche
        icone="plage"
        teinte={TEINTE_CONGE[r.statut]}
        surtitre={`Exercice ${r.exercice}`}
        titre={`${r.type} de ${r.agent}`}
        sousTitre={[r.poste, r.direction].filter(Boolean).join(' · ')}
        pastilles={
          <>
            <span className="pastille">
              <span className="point" aria-hidden="true" />
              {informationDuDg(d) && r.statut === 'ACCORDEE' ? 'Enregistrée, sans accord à demander' : LIBELLES_STATUT_CONGE[r.statut]}
            </span>
            {r.etapeEnAttente && <span className="pastille">En attente de : {r.etapeEnAttente}</span>}
            {d.reserveePar && <span className="pastille">Réservée par le DG : {d.reserveePar}</span>}
            {d.decisionTitre && r.statut !== 'EN_COURS' && (
              <span className="pastille">
                {d.decisionTitre === 'DGA'
                  ? 'Signée par le DGA, par délégation'
                  : d.decisionTitre === 'INTERIM'
                    ? "Signée sur papier par l'intérimaire du DG"
                    : 'Décidée par le DG'}
              </span>
            )}
          </>
        }
        actions={
          <>
            <Link className="bouton bouton-secondaire" to={`/rh/conges/${r.id}/feuille`}>
              Feuille à imprimer
            </Link>
            {d.actions.modifier && <button onClick={() => setFenetre('modifier')}>Modifier</button>}
            {d.actions.modifier && (
              <button className="secondaire" onClick={() => setFenetre('supprimer')}>
                Supprimer
              </button>
            )}
            {d.interim?.modifiable && !d.actions.modifier && !informationDuDg(d) && (
              <button className={d.interim.remplacant ? 'secondaire' : undefined} onClick={() => setFenetre('remplacant')}>
                {d.interim.remplacant ? 'Changer de remplaçant' : 'Proposer mon remplaçant'}
              </button>
            )}
            {d.actions.corriger && (
              <button className="secondaire" onClick={() => setFenetre('corriger')}>
                Corriger (DRH)
              </button>
            )}
            {d.actions.traiter && <button onClick={() => setFenetre('traiter')}>{TITRES_TRAITEMENT[d.actions.traiter]}</button>}
            {d.actions.papier && <button onClick={() => setFenetre('papier')}>Enregistrer la décision signée sur papier</button>}
            {d.actions.reserver && (
              <button className="secondaire" onClick={() => reserver(true)}>
                Me la réserver
              </button>
            )}
            {d.actions.leverReserve && (
              <button className="secondaire" onClick={() => reserver(false)}>
                Laisser aussi le DGA signer
              </button>
            )}
            {d.actions.reviser && (
              <button className="secondaire" onClick={() => setFenetre('reviser')}>
                Revenir sur la décision du DGA
              </button>
            )}
            {d.actions.retablir && <button onClick={() => setFenetre('retablir')}>Rétablir le congé</button>}
            {d.actions.annuler && (
              <button className="secondaire" onClick={() => setFenetre('annuler')}>
                Annuler la demande
              </button>
            )}
          </>
        }
        tuiles={
          <>
            <Tuile libelle="Départ" icone="entree" teinte="bleu">
              {dateFr(r.dateDebut)}
            </Tuile>
            <Tuile libelle="Fin" icone="calendrier" teinte="violet">
              {dateFr(r.dateFin)}
            </Tuile>
            <Tuile libelle="Reprise" icone="horloge" teinte="sarcelle">
              {dateFr(r.dateReprise)}
            </Tuile>
            <Tuile libelle="Jours ouvrables" icone="sablier" teinte="ambre">
              {r.joursOuvrables}
            </Tuile>
            {solde && (
              <Tuile libelle="Solde restant" icone="plage" teinte={solde.restant < 0 ? 'brique' : 'vert'}>
                {solde.restant} jour{Math.abs(solde.restant) > 1 ? 's' : ''}
              </Tuile>
            )}
          </>
        }
      />

      {erreurReserve && (
        <p className="alerte alerte-erreur" role="alert">
          {erreurReserve}
        </p>
      )}
      {r.statut === 'ACCORDEE' && <InterimDuConge demandeId={r.id} />}
      <div className="grille-cartes">
        <CarteFiche titre="Agent" icone="personne" teinte="bleu" sousTitre="Qui part en congé">
          <Ligne libelle="Nom">{r.agent}</Ligne>
          <Ligne libelle="Matricule">{r.matricule}</Ligne>
          <Ligne libelle="Poste">{r.poste}</Ligne>
          <Ligne libelle="Affectation">{r.direction}</Ligne>
        </CarteFiche>
        <CarteFiche titre="Demande" icone="document" teinte="violet" sousTitre="Ce qui a été demandé et par qui">
          <Ligne libelle="Période">
            du {dateFr(r.dateDebut)} au {dateFr(r.dateFin)}, reprise le {dateFr(r.dateReprise)}
          </Ligne>
          {r.chevauchement && (
            <Ligne libelle="Deux exercices">
              <span className="alerte alerte-attention" role="note">
                {texteChevauchement(r.chevauchement)}
              </span>
            </Ligne>
          )}
          {d.interim && <Ligne libelle="Remplaçant proposé">{d.interim.remplacant ?? 'Personne pour le moment'}</Ligne>}
          <Ligne libelle="Motif">{d.motif}</Ligne>
          <Ligne libelle="Saisie par">
            {d.saisiePar}
            {r.pourLeCompte && ' pour le compte de l’agent (formulaire papier signé)'}, le {dateHeureFr(r.soumiseLe)}
          </Ligne>
          {d.pieceJointeId && (
            <Ligne libelle="Pièce jointe">
              <a href={`/api/rh/conges/${r.id}/justificatif`}>Ouvrir le justificatif</a>
            </Ligne>
          )}
          {d.derogation && <Ligne libelle="Dérogation au solde">{d.derogation}</Ligne>}
          {d.papier && (
            <Ligne libelle="Décision">
              <DecisionSurPapier papier={d.papier} url={`/api/rh/conges/${r.id}`} />
            </Ligne>
          )}
        </CarteFiche>
        {d.actions.traiter && <AbsentsEnMemeTemps demandeId={r.id} />}
        {solde && (
          <CarteFiche titre="Solde de l'exercice" icone="plage" teinte="vert" sousTitre={`Exercice ${r.exercice}`} libre>
            <div className="solde-restant">
              <strong className="chiffre-solde">{solde.restant}</strong>
              <span>jours restants sur {autorises}</span>
            </div>
            <div className="jauge" aria-hidden="true">
              <span className="jauge-pris" style={{ width: `${autorises ? (solde.pris / autorises) * 100 : 0}%` }} />
              <span className="jauge-attente" style={{ width: `${autorises ? (solde.enAttente / autorises) * 100 : 0}%` }} />
            </div>
            <p className="petit discret">
              {autorises} jours autorisés, {solde.pris} pris, {solde.enAttente} en attente, <strong>{solde.restant} restants</strong>
            </p>
          </CarteFiche>
        )}
      </div>

      <CarteFiche
        titre="Circuit de la demande"
        icone="frise"
        teinte="sarcelle"
        sousTitre={`${d.historique.length} étape${d.historique.length > 1 ? 's' : ''}`}
        libre
        className="carte-circuit"
      >
        <ol className="frise frise-circuit">
          {d.historique.map((h, i) => (
            <li
              key={i}
              className={
                h.avis === 'FAVORABLE' ? 'frise-favorable' : h.avis === 'DEFAVORABLE' ? 'frise-defavorable' : undefined
              }
            >
              <span className="frise-dates">{dateHeureFr(h.date)}</span>
              <span className="frise-corps">
                <strong>
                  {h.nature === 'RESERVATION' || h.nature === 'REVISION'
                    ? LIBELLES_HISTORIQUE[h.nature]
                    : (h.etape ?? LIBELLES_HISTORIQUE[h.nature] ?? h.nature)}
                </strong>
                <span className="discret">{h.signataire ?? h.auteur}</span>
                {h.codeVerification && (
                  <span className="discret">Signé électroniquement, code {h.codeVerification}</span>
                )}
                {h.signataire && !h.codeVerification && (
                  <span className="discret">Signé sur papier, enregistré par {h.auteur}</span>
                )}
                {h.commentaire && <span className="frise-commentaire">« {h.commentaire} »</span>}
              </span>
              <span>
                {h.avis === 'FAVORABLE' && <span className="pastille pastille-statut-actif">Favorable</span>}
                {h.avis === 'DEFAVORABLE' && <span className="pastille pastille-defavorable">Défavorable</span>}
              </span>
            </li>
          ))}
        </ol>
      </CarteFiche>

      {fenetre === 'traiter' && d.actions.traiter && (
        <Traitement demande={d} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre === 'reviser' && <Revision demande={d} onFermer={() => setFenetre(null)} onFait={fait} />}
      {fenetre === 'retablir' && (
        <Revision demande={d} retablir onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre === 'annuler' && <Annulation demande={d} onFermer={() => setFenetre(null)} onFait={fait} />}
      {fenetre === 'modifier' && (
        <FormulaireDemande
          pourAutrui={aPermission('RH_CONGE_SAISIR_POUR_AUTRUI')}
          existante={d}
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
      {fenetre === 'corriger' && (
        <FormulaireDemande
          pourAutrui={false}
          existante={d}
          correction
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
      {fenetre === 'remplacant' && <ProposerRemplacant demande={d} onFermer={() => setFenetre(null)} onFait={fait} />}
      {fenetre === 'papier' && d.actions.papier && (
        <DialogueDecisionPapier<DemandeDetail>
          interimaire={d.actions.papier}
          url={`/api/rh/conges/${r.id}`}
          objet={`${r.type} de ${r.agent}, du ${dateFr(r.dateDebut)} au ${dateFr(r.dateFin)}`}
          libelles={{ accorder: 'Congé accordé', refuser: 'Congé refusé' }}
          derogation={
            solde && !d.historique.some((h) => h.nature === 'CONTROLE') ? { requise: r.joursOuvrables > solde.restant } : undefined
          }
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
      {fenetre === 'supprimer' && <Suppression demande={d} onFermer={() => setFenetre(null)} onFait={fait} />}
    </section>
  )
}

/** Traitement de l'étape en cours : avis, contrôle ou décision, signé par mot de passe ou code. */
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
  const [signature, setSignature] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const solde = demande.solde
  // Le solde se vérifie au contrôle de la DRH ou, pour un directeur (pas de contrôle), à la décision du DG.
  const verifieSolde =
    nature === 'CONTROLE' || (nature === 'DECISION' && !demande.historique.some((h) => h.nature === 'CONTROLE'))
  const depasse = verifieSolde && !!solde && demande.demande.joursOuvrables > solde.restant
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
          signature,
        }),
      )
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre={TITRES_TRAITEMENT[nature]} onFermer={onFermer}>
      <form onSubmit={envoyer}>
        <Intro icone="valide" teinte="sarcelle" titre={`${demande.demande.type} de ${demande.demande.agent}`}>
          {demande.demande.joursOuvrables} jours ouvrables, du {dateFr(demande.demande.dateDebut)} au{' '}
          {dateFr(demande.demande.dateFin)}.{' '}
          {nature === 'AVIS'
            ? 'Un avis défavorable doit être motivé ; la demande poursuit son circuit.'
            : 'Un refus est motivé et clôt la demande.'}
        </Intro>
        <fieldset className="choix-avis">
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
        {nature === 'DECISION' && demande.interim && (
          <p className="alerte alerte-info" role="note">
            {demande.interim.remplacant
              ? `Remplaçant proposé : ${demande.interim.remplacant}. ${demande.interim.accordDesigne ? "Accorder le congé lui confie l'intérim ; l'administrateur ouvrira ses accès." : 'Le DG confirmera ce choix.'}`
              : "Ce responsable n'a pas encore proposé de remplaçant."}
          </p>
        )}
        {verifieSolde && avis === 'FAVORABLE' && (
          <label>
            Dérogation au solde{depasse ? ' (obligatoire : la demande dépasse le solde)' : ' (si la demande dépasse le solde)'}
            <input value={derogation} required={depasse} onChange={(e) => setDerogation(e.target.value)} maxLength={500} />
          </label>
        )}
        <ChampSignature valeur={signature} onChange={setSignature} />
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit">Signer et enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Le DG revient sur la décision du DGA, avant le début du congé, motif écrit et signature. */
function Revision({
  demande,
  retablir = false,
  onFermer,
  onFait,
}: {
  demande: DemandeDetail
  /** Rétablir un congé annulé (au lieu de revenir sur la décision du DGA). */
  retablir?: boolean
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const [motif, setMotif] = useState('')
  const [derogation, setDerogation] = useState('')
  const [signature, setSignature] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const r = demande.demande
  const versAccord = retablir || r.statut === 'REFUSEE'
  const depasse = versAccord && !!demande.solde && r.joursOuvrables > demande.solde.restant
  // Rétablit un congé annulé, ou revient sur une décision déjà prise.
  const envoyer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      onFait(
        await api.post<DemandeDetail>(`/api/rh/conges/${r.id}/${retablir ? 'retablissement' : 'revision'}`, {
          motif,
          derogation: derogation || null,
          signature,
        }),
      )
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={retablir ? 'Rétablir le congé' : 'Revenir sur la décision du DGA'} onFermer={onFermer}>
      <form onSubmit={envoyer}>
        <Intro icone="alerte" teinte="ambre" titre={`${r.type} de ${r.agent}`}>
          {retablir ? (
            <>
              Ce congé accordé a été annulé. Le rétablir le rend de nouveau <strong>accordé</strong> ; le demandeur
              sera prévenu.
            </>
          ) : (
            <>
              Le DGA a {versAccord ? 'refusé' : 'accordé'} ce congé. Votre décision le rendra{' '}
              <strong>{versAccord ? 'accordé' : 'refusé'}</strong> ; le demandeur et le DGA seront prévenus.
            </>
          )}
        </Intro>
        <label>
          Motif (obligatoire)
          <textarea value={motif} required onChange={(e) => setMotif(e.target.value)} maxLength={500} />
        </label>
        {depasse && (
          <label>
            Dérogation au solde (obligatoire : la demande dépasse le solde)
            <input value={derogation} required onChange={(e) => setDerogation(e.target.value)} maxLength={500} />
          </label>
        )}
        <ChampSignature valeur={signature} onChange={setSignature} />
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit">Signer et enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Annulation d'une demande ; le texte change si le congé est déjà accordé. */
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
    <Dialogue titre="Annuler la demande" onFermer={onFermer} agrandissable={false}>
      <form onSubmit={envoyer}>
        <Intro icone="alerte" teinte="brique" titre={`${demande.demande.type} de ${demande.demande.agent}`}>
          {accordee && informationDuDg(demande) ? "Le congé est enregistré : indiquez pourquoi vous y renoncez." : accordee ? "Le congé est déjà accordé : l'annulation doit être motivée." : 'La demande sera retirée du circuit.'}
        </Intro>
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

/** Suppression par le demandeur, tant qu'aucun supérieur n'a réagi (la demande reste à l'historique, annulée). */
function Suppression({
  demande,
  onFermer,
  onFait,
}: {
  demande: DemandeDetail
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const [erreur, setErreur] = useState<string | null>(null)
  // Suppression de la demande par son auteur, tant que personne ne l'a traitée.
  const envoyer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      onFait(await api.supprimer<DemandeDetail>(`/api/rh/conges/${demande.demande.id}`))
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Supprimer la demande" onFermer={onFermer} agrandissable={false}>
      <form onSubmit={envoyer}>
        <Intro icone="alerte" teinte="brique" titre={`${demande.demande.type} de ${demande.demande.agent}`}>
          Aucun supérieur n'a encore donné son avis : la demande sort du circuit et la personne qui devait
          l'examiner est prévenue.
        </Intro>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Retour
          </button>
          <button type="submit">Supprimer la demande</button>
        </div>
      </form>
    </Dialogue>
  )
}
