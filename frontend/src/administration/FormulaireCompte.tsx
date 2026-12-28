import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import ChoixDirection from '../composants/ChoixDirection.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Section } from '../composants/Formulaire.tsx'
import { messageErreur } from '../composants/outils.ts'
import { accueilleDesComptes, type DirectionVue, type UtilisateurVue } from './types.ts'

/** Création ou modification de la fiche d'un agent. */
interface AgentSansCompte {
  id: number
  matricule: string
  nom: string
  prenom: string
  poste: string | null
  directionId: number | null
  direction: string | null
  courriel: string | null
  telephone: string | null
}

/**
 * Création ou modification d'un compte. Un compte s'ouvre toujours à partir du dossier du personnel (Orelus, 28 déc.) ;
 * la saisie à la main n'est proposée qu'à la mise en service, pour le premier compte de la RH.
 */
export default function FormulaireCompte({
  directions,
  compte,
  onFermer,
  onCree,
  onModifie,
}: {
  directions: DirectionVue[]
  compte?: UtilisateurVue
  onFermer: () => void
  onCree?: (identifiant: string, motDePasse: string) => void
  onModifie?: () => void
}) {
  const [identifiant, setIdentifiant] = useState(compte?.identifiant ?? '')
  const [nom, setNom] = useState(compte?.nom ?? '')
  const [prenom, setPrenom] = useState(compte?.prenom ?? '')
  const [fonction, setFonction] = useState(compte?.fonction ?? '')
  const [courriel, setCourriel] = useState(compte?.courriel ?? '')
  const [telephone, setTelephone] = useState(compte?.telephone ?? '')
  const [directionId, setDirectionId] = useState<number | null>(compte?.directionId ?? null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [champs, setChamps] = useState<Record<string, string>>({})
  // Saisie unique (Orelus, 14 déc.) : le compte d'un agent se crée depuis son dossier du personnel.
  const [agents, setAgents] = useState<AgentSansCompte[] | null>(null)
  const [agentId, setAgentId] = useState<number | null>(null)
  const [sansDossier, setSansDossier] = useState(false)
  const [sansDossierPermis, setSansDossierPermis] = useState(false)
  const [enCours, setEnCours] = useState(false)

  useEffect(() => {
    if (compte) return
    api
      .get<AgentSansCompte[]>('/api/rh/comptes/agents-sans-compte')
      .then(setAgents)
      .catch(() => setAgents([]))
    api
      .get<{ sansDossierPermis: boolean }>('/api/utilisateurs/mise-en-service')
      .then((r) => setSansDossierPermis(r?.sansDossierPermis === true))
      .catch(() => setSansDossierPermis(false))
  }, [compte])

  const choisi = agents?.find((a) => a.id === agentId) ?? null
  const depuisDossier = !compte && !sansDossier

  // Trois cas : compte ouvert depuis un dossier, compte modifié, ou compte saisi à la main (mise en service).
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setChamps({})
    setEnCours(true)
    const corps = { identifiant, nom, prenom, fonction, courriel, telephone, directionId, version: compte?.version }
    try {
      if (depuisDossier) {
        if (!choisi) {
          setErreur('Choisissez l’agent dans les dossiers du personnel.')
          setEnCours(false)
          return
        }
        const r = await api.post<{ identifiant: string; motDePasseProvisoire: string }>(
          `/api/rh/comptes/agents/${choisi.id}`,
          { identifiant },
        )
        onCree?.(r.identifiant, r.motDePasseProvisoire)
      } else if (compte) {
        await api.put(`/api/utilisateurs/${compte.id}`, corps)
        onModifie?.()
      } else {
        const r = await api.post<{ utilisateur: UtilisateurVue; motDePasseProvisoire: string }>('/api/utilisateurs', {
          ...corps,
          roles: [],
        })
        onCree?.(r.utilisateur.identifiant, r.motDePasseProvisoire)
      }
    } catch (ex) {
      setErreur(messageErreur(ex))
      const c = (ex as { champs?: Record<string, string> }).champs
      if (c) setChamps(c)
      setEnCours(false)
    }
  }

  return (
    <Dialogue titre={compte ? `Modifier ${compte.prenom} ${compte.nom}` : 'Nouveau compte'} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <NoteRequis />
        {!compte && (
          <Section titre="Agent" icone="personne" teinte="bleu" colonnes={false}>
            {sansDossierPermis && <div className="choix-origine" role="radiogroup" aria-label="Origine du compte">
              <label className={`carte-choix${!sansDossier ? ' carte-choix-active' : ''}`}>
                <input type="radio" name="origine" checked={!sansDossier} onChange={() => setSansDossier(false)} />
                <strong>Agent de l'ARCA</strong>
                <span className="aide">Repris de son dossier du personnel</span>
              </label>
              <label className={`carte-choix${sansDossier ? ' carte-choix-active' : ''}`}>
                <input type="radio" name="origine" checked={sansDossier} onChange={() => setSansDossier(true)} />
                <strong>Premier compte de la RH</strong>
                <span className="aide">Sans dossier, seulement à la mise en service</span>
              </label>
            </div>}
            {!sansDossier && (
              <>
                <label>
                  <span>
                    Agent (dossier du personnel)
                    <Requis />
                  </span>
                  <select value={agentId ?? ''} onChange={(e) => setAgentId(e.target.value === '' ? null : Number(e.target.value))} required>
                    <option value="">{agents === null ? 'Chargement…' : agents.length === 0 ? 'Aucun agent sans compte' : 'Choisir l’agent'}</option>
                    {(agents ?? []).map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.nom} {a.prenom} ({a.matricule}){a.direction ? ` – ${a.direction}` : ''}
                      </option>
                    ))}
                  </select>
                </label>
                {choisi && (
                  <dl className="fiche-reprise" aria-label="Fiche reprise du dossier">
                    <dt>Nom</dt><dd>{choisi.nom} {choisi.prenom}</dd>
                    <dt>Fonction</dt><dd>{choisi.poste ?? '—'}</dd>
                    <dt>Rattachement</dt><dd>{choisi.direction ?? '—'}</dd>
                    <dt>Courriel</dt><dd>{choisi.courriel ?? '—'}</dd>
                    <dt>Téléphone</dt><dd>{choisi.telephone ?? '—'}</dd>
                  </dl>
                )}
                <p className="aide">
                  L'agent n'est pas dans la liste ? La RH doit d'abord enregistrer son dossier du personnel.
                </p>
                <p className="aide">
                  Ces informations viennent du dossier du personnel et se modifient là-bas, par la RH ; le compte suit.
                </p>
              </>
            )}
          </Section>
        )}
        {!depuisDossier && (
          <Section titre="Identité et rattachement" icone="mallette" teinte="violet">
            <label>
              <span>
                Nom
                <Requis />
              </span>
              <input value={nom} onChange={(e) => setNom(e.target.value)} required />
            </label>
            <label>
              <span>
                Prénom
                <Requis />
              </span>
              <input value={prenom} onChange={(e) => setPrenom(e.target.value)} required />
            </label>
            <label className="pleine-largeur">
              Fonction
              <input value={fonction} onChange={(e) => setFonction(e.target.value)} placeholder="Ex. : Comptable" />
            </label>
            <div className="pleine-largeur">
              <ChoixDirection
                libelle={compte ? 'Rattachement (un changement est une mutation)' : 'Rattachement'}
                directions={directions}
                valeur={directionId}
                onChange={setDirectionId}
                filtre={(d) => accueilleDesComptes(d.type)}
              />
            </div>
            <label>
              Courriel
              <input type="email" value={courriel} onChange={(e) => setCourriel(e.target.value)} placeholder="nom@arca.gouv.ht" />
              {champs.courriel && <span className="erreur-champ">{champs.courriel}</span>}
            </label>
            <label>
              Téléphone
              <input value={telephone} onChange={(e) => setTelephone(e.target.value)} placeholder="+509 3712-3456" />
            </label>
          </Section>
        )}
        {!compte && (
          <Section titre="Connexion" icone="cle" teinte="ambre" colonnes={false}>
            <label>
              <span>
                Identifiant de connexion
                <Requis />
              </span>
              <input
                value={identifiant}
                onChange={(e) => setIdentifiant(e.target.value)}
                placeholder="ex. mjoseph (reprendra l'identifiant Active Directory)"
                required
              />
            </label>
            <p className="aide">
              Un mot de passe provisoire sera généré et affiché une seule fois. Les rôles s'attribuent ensuite depuis la
              fiche du compte.
            </p>
          </Section>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit" disabled={enCours}>
            {enCours ? 'Enregistrement…' : compte ? 'Enregistrer' : 'Créer le compte'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
