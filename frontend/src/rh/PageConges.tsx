import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, requete } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { Tuile } from '../composants/Fiche.tsx'
import { Intro, Section } from '../composants/Formulaire.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import RechercheAgent from '../composants/RechercheAgent.tsx'
import { correspond } from '../composants/recherche.ts'
import { texteChevauchement } from './chevauchement.ts'
import { ACCES_RH } from './acces.ts'
import {
  LIBELLES_STATUT_CONGE,
  type AgentCourt,
  type DemandeDetail,
  type DemandeResume,
  type PieceVue,
  type Simulation,
  type TypeConge,
} from './types.ts'
import { SectionRemplacant } from './ChampRemplacant.tsx'
import ChampSignature from './ChampSignature.tsx'
import CalendrierAbsences from './CalendrierAbsences.tsx'
import ExtraitDecret from './ExtraitDecret.tsx'

type Vue = 'MES_DEMANDES' | 'A_TRAITER' | 'TOUTES' | 'CALENDRIER'

/** Demandes de congé (RH-02) : les miennes, celles que je dois traiter, toutes celles que je vois. */
export default function PageConges() {
  const { aPermission } = useAuth()
  const [params, setParams] = useSearchParams()
  // ?nouvelle=1 (lien « Demander un congé » de l'accueil) ouvre directement le formulaire.
  const [creation, setCreation] = useState(() => params.get('nouvelle') === '1')
  const navigate = useNavigate()
  const traite = ACCES_RH.traitement.some(aPermission)
  const onglets: { vue: Vue; libelle: string; visible: boolean }[] = [
    { vue: 'MES_DEMANDES', libelle: 'Mes demandes', visible: true },
    { vue: 'A_TRAITER', libelle: 'À traiter', visible: traite },
    { vue: 'TOUTES', libelle: 'Toutes', visible: traite || aPermission('RH_CONGE_SAISIR_POUR_AUTRUI') },
    { vue: 'CALENDRIER', libelle: 'Calendrier des absences', visible: traite },
  ]
  const visibles = onglets.filter((o) => o.visible)
  const vue = visibles.find((o) => o.vue === params.get('vue'))?.vue ?? visibles[0].vue
  const { donnees, erreur } = useDonnees<DemandeResume[]>(
    vue === 'CALENDRIER' ? null : `/api/rh/conges?vue=${vue}`,
  )
  const [recherche, setRecherche] = useState('')
  // « Mes demandes » ne montre qu'un agent : la recherche ne sert que dans les autres vues.
  const cherche = vue === 'MES_DEMANDES' ? '' : recherche.trim()
  const demandes = donnees?.filter((d) => correspond(cherche, d.agent, d.matricule)) ?? []

  return (
    <section>
      <div className="titre-page">
        <h1>Congés</h1>
        <button onClick={() => setCreation(true)}>Nouvelle demande</button>
      </div>
      {visibles.length > 1 && (
        <div className="barre-actions" role="tablist">
          {visibles.map((o) => (
            <button
              key={o.vue}
              role="tab"
              aria-selected={o.vue === vue}
              className={o.vue === vue ? '' : 'secondaire'}
              onClick={() => setParams({ vue: o.vue })}
            >
              {o.libelle}
            </button>
          ))}
        </div>
      )}
      {vue === 'CALENDRIER' && <CalendrierAbsences />}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {vue !== 'CALENDRIER' && vue !== 'MES_DEMANDES' && donnees && donnees.length > 0 && (
        <div className="filtres">
          <RechercheAgent valeur={recherche} onChange={setRecherche} />
        </div>
      )}
      {vue !== 'CALENDRIER' && donnees && demandes.length === 0 && (
        <p className="discret">{cherche && donnees.length > 0 ? `Aucune demande pour « ${cherche} ».` : 'Aucune demande.'}</p>
      )}
      {vue !== 'CALENDRIER' && demandes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Agent</th>
              <th>Type</th>
              <th>Période</th>
              <th>Jours</th>
              <th>État</th>
            </tr>
          </thead>
          <tbody>
            {demandes.map((d) => (
              <tr key={d.id}>
                <td>
                  <Link to={`/rh/conges/${d.id}`}>{d.agent}</Link>
                  <div className="discret">{d.direction}</div>
                </td>
                <td>{d.type}</td>
                <td>
                  du {dateFr(d.dateDebut)} au {dateFr(d.dateFin)}
                </td>
                <td>{d.joursOuvrables}</td>
                <td>
                  {LIBELLES_STATUT_CONGE[d.statut]}
                  {d.etapeEnAttente && <div className="discret">{d.etapeEnAttente}</div>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {creation && (
        <FormulaireDemande
          pourAutrui={aPermission('RH_CONGE_SAISIR_POUR_AUTRUI')}
          onFermer={() => setCreation(false)}
          onFait={(d) => navigate(`/rh/conges/${d.demande.id}`)}
        />
      )}
    </section>
  )
}

/**
 * Formulaire d'une demande de congé : nouvelle demande, ou modification de {@code existante} par le
 * demandeur tant qu'aucun supérieur n'a réagi.
 */
export function FormulaireDemande({
  pourAutrui,
  existante,
  correction = false,
  onFermer,
  onFait,
}: {
  pourAutrui: boolean
  existante?: DemandeDetail
  /** Correction par la DRH d'une erreur du demandeur : raison obligatoire. */
  correction?: boolean
  onFermer: () => void
  onFait: (d: DemandeDetail) => void
}) {
  const e0 = existante?.demande
  const { donnees: types } = useDonnees<TypeConge[]>('/api/rh/conges/types')
  const { donnees: sansCompte } = useDonnees<AgentCourt[]>(
    pourAutrui && !existante ? '/api/rh/conges/agents-sans-compte' : null,
  )
  const [agentId, setAgentId] = useState<number | null>(e0?.pourLeCompte ? e0.agentId : null)
  const [typeId, setTypeId] = useState<number | null>(e0?.typeId ?? null)
  const [dateDebut, setDateDebut] = useState(e0?.dateDebut ?? '')
  const [dateFin, setDateFin] = useState(e0?.dateFin ?? '')
  const [motif, setMotif] = useState(existante?.motif ?? '')
  const [remplacantId, setRemplacantId] = useState<number | null>(existante?.interim?.remplacantId ?? null)
  const [raison, setRaison] = useState('')
  const [signature, setSignature] = useState('')
  const [fichier, setFichier] = useState<File | null>(null)
  const [simulation, setSimulation] = useState<Simulation | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)

  const actifs = types?.filter((t) => t.actif) ?? []
  const type = actifs.find((t) => t.id === typeId) ?? actifs[0]
  const corps = {
    agentId,
    typeId: type?.id,
    dateDebut,
    dateFin,
    motif: motif || null,
    ...(remplacantId !== null && !agentId && { remplacantId }),
  }

  useEffect(() => {
    if (!type || !dateDebut || !dateFin || dateFin < dateDebut) return
    let annule = false
    api
      .post<Simulation>(`/api/rh/conges/simulation${e0 ? `?demande=${e0.id}` : ''}`, {
        agentId,
        typeId: type.id,
        dateDebut,
        dateFin,
      })
      .then((s) => {
        if (!annule) {
          setSimulation(s)
          setErreur(null)
        }
      })
      .catch((e) => {
        if (!annule) {
          setSimulation(null)
          setErreur(messageErreur(e))
        }
      })
    return () => {
      annule = true
    }
  }, [agentId, type, dateDebut, dateFin, e0])

  // Envoie le justificatif d'abord, puis la demande (nouvelle, modifiée ou corrigée par la DRH).
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    if (agentId && !fichier && !existante) {
      setErreur("Joignez le formulaire de demande signé par l'agent.")
      return
    }
    setEnvoi(true)
    try {
      let pieceJointeId: number | null = null
      if (fichier) {
        const donnees = new FormData()
        donnees.append('fichier', fichier)
        const suffixe = agentId ? `?agentId=${agentId}` : ''
        pieceJointeId = (await requete<PieceVue>('POST', `/api/rh/conges/justificatifs${suffixe}`, donnees)).id
      }
      onFait(
        correction && existante
          ? await api.put<DemandeDetail>(`/api/rh/conges/${existante.demande.id}/correction`, {
              typeId: corps.typeId,
              dateDebut,
              dateFin,
              motif: motif || null,
              raison,
            })
          : existante
          ? await api.put<DemandeDetail>(`/api/rh/conges/${existante.demande.id}`, { ...corps, pieceJointeId })
          : await api.post<DemandeDetail>('/api/rh/conges', { ...corps, pieceJointeId, signature }),
      )
    } catch (ex) {
      setErreur(messageErreur(ex))
      setEnvoi(false)
    }
  }

  const solde = simulation?.solde
  const depasse = solde && simulation && simulation.joursOuvrables > solde.restant - solde.enAttente
  const pluriel = (n: number) => (n > 1 ? 's' : '')

  return (
    <Dialogue
      titre={
        correction && existante
          ? `Corriger la demande n° ${existante.demande.id}`
          : existante
            ? `Modifier la demande n° ${existante.demande.id}`
            : 'Nouvelle demande de congé'
      }
      onFermer={onFermer}
      grande
    >
      <form onSubmit={soumettre} className="formulaire-conge">
        <header className="entete-demande-conge">
          <img src="/logo/arca-simplifie.svg" alt="" width="44" height="44" />
          <div>
            <strong>Autorité de Régulation et de Contrôle des Assurances</strong>
            <span>Direction des ressources humaines</span>
            <span className="entete-demande-titre">Demande d'autorisation de congé</span>
          </div>
        </header>
        <Intro icone="plage" teinte="vert" titre="Circuit de la demande">
          Avis du chef de service, puis du directeur, contrôle de la DRH et décision de la Direction générale. Le DG informe seulement du sien.
          Week-ends et jours fériés ne comptent pas.
        </Intro>

        {correction && (
          <Section titre="Correction par la DRH" icone="alerte" teinte="brique" colonnes={false}>
            <p className="aide">
              Correction d'une erreur du demandeur. Le circuit reste où il en est ; le demandeur et la personne qui
              doit examiner la demande sont prévenus, avec la raison.
            </p>
            <label>
              Erreur corrigée (obligatoire)
              <input value={raison} required onChange={(e) => setRaison(e.target.value)} maxLength={500} />
            </label>
          </Section>
        )}
        {existante && !correction && (
          <p className="alerte alerte-info">
            Vous pouvez modifier votre demande tant qu'aucun supérieur n'a donné son avis. La personne qui doit
            l'examiner sera prévenue du changement.
          </p>
        )}

        {pourAutrui && !existante && (
          <Section titre="Demandeur" icone="personne" teinte="bleu">
            <label>
              Pour
              <select value={agentId ?? ''} onChange={(e) => setAgentId(e.target.value ? Number(e.target.value) : null)}>
                <option value="">Moi-même</option>
                {sansCompte?.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.nomComplet} ({a.matricule}){a.avecCompte ? '' : ', sans compte'}
                  </option>
                ))}
              </select>
            </label>
            {agentId && (
              <p className="alerte alerte-info">
                Saisie pour le compte de l'agent : joignez son formulaire de demande signé. La saisie est tracée à votre
                nom, la demande suit le circuit habituel et l'agent qui a un compte en est prévenu.
              </p>
            )}
          </Section>
        )}

        <Section titre="Congé demandé" icone="plage" teinte="vert">
          <label>
            Type de congé
            <select value={type?.id ?? ''} onChange={(e) => setTypeId(Number(e.target.value))}>
              {actifs.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.libelle}
                </option>
              ))}
            </select>
          </label>
          <div className="aides-type-conge">
            {type?.plafondJours && (
              <p className="aide">
                {type.libelle} : {type.plafondJours} jours ouvrables au plus {type.plafondParExercice ? 'par exercice' : 'par demande'}.
              </p>
            )}
            {type?.imputeSur && (
              <p className="aide">
                Absence payée, comme tout congé. Les jours sont comptés sur le {type.imputeSur.toLowerCase()} : ils
                diminuent les jours qui vous restent cette année, pas le salaire (décret de 2005, art. 109).
              </p>
            )}
            {type?.justificatifRequis && !agentId && (
              <p className="aide">Ce type de congé demande un justificatif : la DRH le vérifiera au contrôle.</p>
            )}
          </div>
        </Section>

        <Section titre="Période" icone="calendrier" teinte="violet">
          <label>
            Du
            <input
              type="date"
              required
              value={dateDebut}
              min={correction ? undefined : aujourdhuiIso()}
              onChange={(e) => setDateDebut(e.target.value)}
            />
          </label>
          <label>
            Au (inclus)
            <input type="date" required value={dateFin} min={dateDebut} onChange={(e) => setDateFin(e.target.value)} />
          </label>
          {simulation ? (
            <dl className="tuiles-conge pleine-largeur" aria-label="Récapitulatif">
              <Tuile libelle="Durée" icone="sablier" teinte="violet">
                {simulation.joursOuvrables} jour{pluriel(simulation.joursOuvrables)} ouvrable{pluriel(simulation.joursOuvrables)}
              </Tuile>
              <Tuile libelle="Reprise du travail" icone="entree" teinte="vert">
                {dateFr(simulation.dateReprise)}
              </Tuile>
              <Tuile libelle="Exercice" icone="calendrier" teinte="bleu">
                {simulation.libelleExercice}
              </Tuile>
              {simulation.chevauchement && (
                <p className="alerte alerte-attention pleine-largeur" role="note">
                  {texteChevauchement(simulation.chevauchement)}
                </p>
              )}
            </dl>
          ) : (
            <p className="aide">Choisissez les dates : la durée en jours ouvrables et la date de reprise s'affichent ici.</p>
          )}
        </Section>

        {!correction && !agentId && (
          <SectionRemplacant du={dateDebut} au={dateFin} valeur={remplacantId} onChange={setRemplacantId} />
        )}

        {solde && (
          <Section titre="Votre solde" icone="argent" teinte={depasse ? 'brique' : 'ambre'}>
            <dl className="tuiles-conge pleine-largeur">
              <Tuile libelle="Droit de l'exercice" icone="diplome" teinte="ambre">
                {solde.acquis} jours ({solde.anneesService} an{pluriel(solde.anneesService)} de service)
              </Tuile>
              {solde.report > 0 && (
                <Tuile libelle="Reste de l'exercice passé" icone="frise" teinte="sarcelle">
                  {solde.report} jours, utilisables tout de suite
                </Tuile>
              )}
              {type?.code === 'ANNUEL' && (
                <Tuile libelle="Utilisables à partir du" icone="horloge" teinte="bleu">
                  {dateFr(solde.ouverture)}
                </Tuile>
              )}
              <Tuile libelle="Solde restant" icone="valide" teinte={depasse ? 'brique' : 'vert'}>
                {solde.restant} jour{pluriel(solde.restant)}
                {solde.enAttente > 0 && ` (dont ${solde.enAttente} déjà demandés, en attente)`}
              </Tuile>
            </dl>
            {depasse && (
              <p className="alerte alerte-info">
                La demande dépasse le solde restant : il faudra une dérogation motivée, sauf pour le DG.
              </p>
            )}
          </Section>
        )}

        <Section titre="Motif et pièce jointe" icone="commentaire" teinte="sarcelle">
          <label>
            Motif ou précisions
            <input value={motif} onChange={(e) => setMotif(e.target.value)} maxLength={500} />
          </label>
          <label>
            {correction ? 'Pièce jointe' : existante ? 'Nouvelle pièce jointe (facultative, remplace la précédente)' : agentId ? 'Formulaire signé' : type?.justificatifRequis ? 'Justificatif (certificat…)' : 'Pièce jointe (facultative)'}
            <input
              type="file"
              accept=".pdf,.jpg,.jpeg,.png"
              onChange={(e) => setFichier(e.target.files?.[0] ?? null)}
            />
          </label>
        </Section>

        <details className="details-decret">
          <summary>Ce que dit le décret de 2005 (fonctionnaires et contractuels)</summary>
          <ExtraitDecret codeType={type?.code} />
        </details>
        {!existante && <ChampSignature valeur={signature} onChange={setSignature} />}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" disabled={envoi}>
            {envoi ? 'Envoi…' : correction ? 'Enregistrer la correction' : existante ? 'Enregistrer les changements' : 'Signer et soumettre'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Date du jour au format AAAA-MM-JJ, heure locale (un congé ne commence pas dans le passé). */
function aujourdhuiIso(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
