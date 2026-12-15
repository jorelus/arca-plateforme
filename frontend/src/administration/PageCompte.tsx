import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import type { EtatSession } from '../auth/types.ts'
import { useAuth } from '../auth/useAuth.ts'
import ChoixDirection from '../composants/ChoixDirection.tsx'
import ChoixPhoto from '../composants/ChoixPhoto.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import FormulaireCompte from './FormulaireCompte.tsx'
import MotDePasseAffiche from './MotDePasseAffiche.tsx'
import {
  accueilleDesComptes,
  LIBELLES_STATUT,
  type AttributionVue,
  type DirectionVue,
  type RoleVue,
  type Statut,
  type UtilisateurVue,
} from './types.ts'

interface Detail {
  utilisateur: UtilisateurVue
  roles: AttributionVue[]
  photoVersion: number | null
}

/** Fiche d'un compte : informations, actions de l'administrateur et rôles (SOC-05, SOC-07). */
export default function PageCompte() {
  const { id } = useParams()
  const { aPermission, etat, mettreAJour } = useAuth()
  const naviguer = useNavigate()
  const { donnees, erreur, recharger } = useDonnees<Detail>(`/api/utilisateurs/${id}`)
  const { donnees: directions } = useDonnees<DirectionVue[]>('/api/directions')
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  const [motDePasse, setMotDePasse] = useState<string | null>(null)
  const [edition, setEdition] = useState(false)
  const [ajoutRole, setAjoutRole] = useState(false)
  const [changementPoste, setChangementPoste] = useState(false)

  const gerer = aPermission('SOCLE_UTILISATEUR_GERER')
  const attribuer = aPermission('SOCLE_ROLE_ATTRIBUER')

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p>Chargement…</p>
  const u = donnees.utilisateur
  const soiMeme = etat.utilisateur?.id === u.id
  // Personne ne modifie ses propres rôles : un autre administrateur doit le faire.
  const modifierRoles = attribuer && !soiMeme

  const agir = async (action: () => Promise<unknown>, succes: string) => {
    setMessage(null)
    setErreurAction(null)
    try {
      await action()
      setMessage(succes)
      recharger()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  const changerStatut = (statut: Statut, libelle: string) => {
    const motif = statut === 'ACTIF' ? '' : window.prompt(`Motif (${libelle.toLowerCase()}) :`) ?? null
    if (motif === null) return
    agir(() => api.post(`/api/utilisateurs/${u.id}/statut`, { statut, motif }), `${libelle} effectuée.`)
  }

  return (
    <section>
      <p>
        <Link to="/administration/comptes">← Comptes</Link>
      </p>
      <div className="titre-page">
        <h1>
          {u.prenom} {u.nom}
        </h1>
        {gerer && u.statut !== 'DESACTIVE' && !u.dossierPersonnel && <button onClick={() => setEdition(true)}>Modifier</button>}
        {gerer && u.statut !== 'DESACTIVE' && u.dossierPersonnel && (
          <button onClick={() => setChangementPoste(true)}>Changer le poste</button>
        )}
      </div>
      {u.dossierPersonnel && (
        <p className="aide">
          Fiche tenue par le dossier du personnel {u.dossierPersonnel} : le nom, le rattachement, le courriel et le
          téléphone se modifient dans le dossier, par la RH, et le compte suit. Le poste peut aussi être changé ici : il
          est alors écrit dans le dossier.
        </p>
      )}
      {motDePasse && (
        <MotDePasseAffiche
          titre="Mot de passe réinitialisé"
          motDePasse={motDePasse}
          onFermer={() => setMotDePasse(null)}
        />
      )}
      {message && <p className="alerte alerte-info">{message}</p>}
      {erreurAction && <p className="alerte alerte-erreur" role="alert">{erreurAction}</p>}

      <ChoixPhoto
        id={u.id}
        prenom={u.prenom}
        nom={u.nom}
        version={donnees.photoVersion}
        url={`/api/utilisateurs/${u.id}/photo`}
        modifiable={gerer && u.statut !== 'DESACTIVE'}
        onModifiee={recharger}
      />
      <dl className="fiche">
        <dt>Identifiant</dt>
        <dd>
          {u.identifiant} <span className="discret">({u.sourceAuth === 'LOCAL' ? 'compte local' : 'Active Directory'})</span>
        </dd>
        <dt>Fonction</dt>
        <dd>{u.fonction}</dd>
        <dt>Rattachement</dt>
        <dd>{u.directionLibelle}</dd>
        <dt>Courriel</dt>
        <dd>{u.courriel}</dd>
        <dt>Téléphone</dt>
        <dd>{u.telephone}</dd>
        <dt>Statut</dt>
        <dd>
          {LIBELLES_STATUT[u.statut]}
          {u.verrouille && ' · verrouillé temporairement'}
          {u.doitChangerMotDePasse && ' · mot de passe provisoire'}
        </dd>
        <dt>Double authentification</dt>
        <dd>{u.doubleAuthentification ? 'Activée' : 'Non activée'}</dd>
        <dt>Dernière connexion</dt>
        <dd>{dateHeureFr(u.derniereConnexion) || 'Jamais'}</dd>
      </dl>

      {gerer && u.statut !== 'DESACTIVE' && (
        <div className="barre-actions">
          {u.sourceAuth === 'LOCAL' && (
            <button
              className="secondaire"
              onClick={async () => {
                try {
                  const r = await api.post<{ motDePasseProvisoire: string }>(
                    `/api/utilisateurs/${u.id}/mot-de-passe-provisoire`,
                  )
                  setMotDePasse(r.motDePasseProvisoire)
                  recharger()
                } catch (e) {
                  setErreurAction(messageErreur(e))
                }
              }}
            >
              Réinitialiser le mot de passe
            </button>
          )}
          {u.verrouille && (
            <button className="secondaire" onClick={() => agir(() => api.post(`/api/utilisateurs/${u.id}/deverrouillage`), 'Compte débloqué.')}>
              Débloquer
            </button>
          )}
          {u.doubleAuthentification && (
            <button
              className="secondaire"
              onClick={() =>
                agir(
                  () => api.post(`/api/utilisateurs/${u.id}/double-authentification/reinitialisation`),
                  "Double authentification réinitialisée : l'application sera réenregistrée à la prochaine connexion.",
                )
              }
            >
              Réinitialiser la double authentification
            </button>
          )}
          {!soiMeme && u.statut === 'ACTIF' && (
            <button
              className="secondaire"
              title="Voir les menus et les données de cet agent, en lecture seule"
              onClick={async () => {
                setErreurAction(null)
                try {
                  mettreAJour(await api.post<EtatSession>(`/api/utilisateurs/${u.id}/apercu`))
                  naviguer('/')
                } catch (e) {
                  setErreurAction(messageErreur(e))
                }
              }}
            >
              Voir comme cet agent
            </button>
          )}
          {!soiMeme && u.statut === 'ACTIF' && (
            <button className="secondaire" onClick={() => changerStatut('SUSPENDU', 'Suspension')}>
              Suspendre
            </button>
          )}
          {u.statut === 'SUSPENDU' && (
            <button className="secondaire" onClick={() => changerStatut('ACTIF', 'Réactivation')}>
              Réactiver
            </button>
          )}
          {!soiMeme && (
            <button className="danger" onClick={() => changerStatut('DESACTIVE', 'Désactivation')}>
              Désactiver (départ)
            </button>
          )}
        </div>
      )}

      <div className="titre-page">
        <h2>Rôles</h2>
        {modifierRoles && u.statut !== 'DESACTIVE' && <button onClick={() => setAjoutRole(true)}>Attribuer un rôle</button>}
      </div>
      {attribuer && soiMeme && (
        <p className="discret">Vos propres rôles ne peuvent être modifiés que par un autre administrateur.</p>
      )}
      <table className="tableau">
        <thead>
          <tr>
            <th>Rôle</th>
            <th>Portée</th>
            <th>Période</th>
            <th>Motif</th>
            {modifierRoles && <th />}
          </tr>
        </thead>
        <tbody>
          {donnees.roles.map((a) => {
            const aujourdhui = aujourdhuiIso()
            const echue = a.dateFin !== null && a.dateFin < aujourdhui
            const inactive = a.retiree || echue
            return (
              <tr key={a.id} className={inactive ? 'retiree' : ''}>
                <td>{a.roleLibelle}</td>
                <td>
                  {a.directionLibelle ?? "Toute l'ARCA"}
                  {a.directionId && !a.inclutSousDirections && <span className="discret"> (sans les entités rattachées)</span>}
                </td>
                <td>
                  du {dateFr(a.dateDebut)}
                  {a.dateFin ? ` au ${dateFr(a.dateFin)}` : ', sans fin'}
                  {a.retiree && <span className="discret"> · retiré</span>}
                  {echue && !a.retiree && <span className="discret"> · terminé</span>}
                </td>
                <td>{a.motif}</td>
                {modifierRoles && (
                  <td>
                    {!inactive && (
                      <button
                        className="lien"
                        onClick={() => {
                          const motif = window.prompt('Motif du retrait :')
                          if (motif !== null)
                            agir(() => api.post(`/api/utilisateurs/${u.id}/roles/${a.id}/retrait`, { motif }), 'Rôle retiré.')
                        }}
                      >
                        Retirer
                      </button>
                    )}
                  </td>
                )}
              </tr>
            )
          })}
          {donnees.roles.length === 0 && (
            <tr>
              <td colSpan={5} className="discret">
                Aucun rôle attribué.
              </td>
            </tr>
          )}
        </tbody>
      </table>

      {edition && directions && (
        <FormulaireCompte
          directions={directions}
          compte={u}
          onFermer={() => setEdition(false)}
          onModifie={() => {
            setEdition(false)
            setMessage('Fiche enregistrée.')
            recharger()
          }}
        />
      )}
      {changementPoste && (
        <DialoguePoste
          compte={u}
          onFermer={() => setChangementPoste(false)}
          onEnregistre={() => {
            setChangementPoste(false)
            setMessage(u.dossierPersonnel ? `Poste changé, dans le compte et dans le dossier ${u.dossierPersonnel}.` : 'Poste changé.')
            recharger()
          }}
        />
      )}
      {ajoutRole && directions && (
        <AttributionRole
          utilisateurId={u.id}
          directions={directions}
          onFermer={() => setAjoutRole(false)}
          onEnregistre={() => {
            setAjoutRole(false)
            setMessage('Rôle attribué.')
            recharger()
          }}
        />
      )}
    </section>
  )
}

function AttributionRole({
  utilisateurId,
  directions,
  onFermer,
  onEnregistre,
}: {
  utilisateurId: number
  directions: DirectionVue[]
  onFermer: () => void
  onEnregistre: () => void
}) {
  const { donnees: roles } = useDonnees<RoleVue[]>('/api/roles')
  const [roleId, setRoleId] = useState<number | null>(null)
  const [directionId, setDirectionId] = useState<number | null>(null)
  const [inclut, setInclut] = useState(true)
  const [dateDebut, setDateDebut] = useState(aujourdhuiIso)
  const [dateFin, setDateFin] = useState('')
  const [motif, setMotif] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post(`/api/utilisateurs/${utilisateurId}/roles`, {
        roleId,
        directionId,
        inclutSousDirections: inclut,
        dateDebut,
        dateFin: dateFin || null,
        motif,
      })
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Attribuer un rôle" onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <label>
          Rôle
          <select value={roleId ?? ''} onChange={(e) => setRoleId(Number(e.target.value))} required>
            <option value="">— Choisir —</option>
            {roles
              ?.filter((r) => r.actif)
              .map((r) => (
                <option key={r.id} value={r.id}>
                  {r.libelle}
                </option>
              ))}
          </select>
        </label>
        <ChoixDirection
          libelle="Portée"
          directions={directions}
          valeur={directionId}
          onChange={setDirectionId}
          videAutorise
          libelleVide="Toute l'ARCA"
          filtre={(d) => accueilleDesComptes(d.type)}
        />
        {directionId && (
          <label className="case">
            <input type="checkbox" checked={inclut} onChange={(e) => setInclut(e.target.checked)} />
            Inclure les entités rattachées (services, sections)
          </label>
        )}
        <div className="grille-2">
          <label>
            Début
            <input type="date" value={dateDebut} onChange={(e) => setDateDebut(e.target.value)} required />
          </label>
          <label>
            Fin (intérim, facultatif)
            <input type="date" value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
          </label>
        </div>
        <label>
          Motif
          <input value={motif} onChange={(e) => setMotif(e.target.value)} maxLength={255} />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Attribuer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Changement du poste par l'administrateur : le dossier du personnel est mis à jour en même temps. */
function DialoguePoste({
  compte,
  onFermer,
  onEnregistre,
}: {
  compte: UtilisateurVue
  onFermer: () => void
  onEnregistre: () => void
}) {
  const [fonction, setFonction] = useState(compte.fonction ?? '')
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.put(`/api/utilisateurs/${compte.id}/fonction`, { fonction, version: compte.version })
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre="Changer le poste" onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <label>
          Fonction (poste)
          <input value={fonction} onChange={(e) => setFonction(e.target.value)} maxLength={150} required autoFocus />
        </label>
        {compte.dossierPersonnel && (
          <p className="aide">Le nouveau poste sera aussi écrit dans le dossier du personnel {compte.dossierPersonnel}, et tracé au journal.</p>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}
