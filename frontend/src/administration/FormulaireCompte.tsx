import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import ChoixDirection from '../composants/ChoixDirection.tsx'
import Dialogue from '../composants/Dialogue.tsx'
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

  useEffect(() => {
    if (compte) return
    api
      .get<AgentSansCompte[]>('/api/rh/comptes/agents-sans-compte')
      .then(setAgents)
      .catch(() => setAgents([]))
  }, [compte])

  const choisi = agents?.find((a) => a.id === agentId) ?? null
  const depuisDossier = !compte && !sansDossier

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setChamps({})
    const corps = { identifiant, nom, prenom, fonction, courriel, telephone, directionId, version: compte?.version }
    try {
      if (depuisDossier) {
        if (!choisi) {
          setErreur('Choisissez l’agent dans les dossiers du personnel.')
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
    }
  }

  return (
    <Dialogue titre={compte ? `Modifier ${compte.prenom} ${compte.nom}` : 'Nouveau compte'} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        {!compte && (
          <>
            {!sansDossier && (
              <>
                <label>
                  Agent (dossier du personnel)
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
                  Ces informations viennent du dossier du personnel et se modifient là-bas, par la RH ; le compte suit.
                </p>
              </>
            )}
            <label className="case">
              <input type="checkbox" checked={sansDossier} onChange={(e) => setSansDossier(e.target.checked)} />
              Compte sans dossier du personnel (compte technique ou de démonstration)
            </label>
          </>
        )}
        {!compte && (
          <label>
            Identifiant de connexion
            <input
              value={identifiant}
              onChange={(e) => setIdentifiant(e.target.value)}
              placeholder="ex. mjoseph (reprendra l'identifiant Active Directory)"
              required
            />
          </label>
        )}
        {!depuisDossier && (
          <>
        <div className="grille-2">
          <label>
            Nom
            <input value={nom} onChange={(e) => setNom(e.target.value)} required />
          </label>
          <label>
            Prénom
            <input value={prenom} onChange={(e) => setPrenom(e.target.value)} required />
          </label>
        </div>
        <label>
          Fonction
          <input value={fonction} onChange={(e) => setFonction(e.target.value)} />
        </label>
        <ChoixDirection
          libelle={compte ? 'Rattachement (un changement est une mutation)' : 'Rattachement'}
          directions={directions}
          valeur={directionId}
          onChange={setDirectionId}
          filtre={(d) => accueilleDesComptes(d.type)}
        />
        <div className="grille-2">
          <label>
            Courriel
            <input type="email" value={courriel} onChange={(e) => setCourriel(e.target.value)} />
            {champs.courriel && <span className="erreur-champ">{champs.courriel}</span>}
          </label>
          <label>
            Téléphone
            <input value={telephone} onChange={(e) => setTelephone(e.target.value)} />
          </label>
        </div>
          </>
        )}
        {!compte && (
          <p className="aide">
            Un mot de passe provisoire sera généré. Les rôles s'attribuent ensuite depuis la fiche du compte.
          </p>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">{compte ? 'Enregistrer' : 'Créer le compte'}</button>
        </div>
      </form>
    </Dialogue>
  )
}
