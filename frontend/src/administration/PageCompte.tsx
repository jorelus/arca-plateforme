import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import type { EtatSession } from '../auth/types.ts'
import { useAuth } from '../auth/useAuth.ts'
import ChoixDirection from '../composants/ChoixDirection.tsx'
import ChoixPhoto from '../composants/ChoixPhoto.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { CarteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import Icone from '../composants/Icone.tsx'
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

/** Couleur du compte selon son statut. */
const TEINTE_STATUT: Record<Statut, Teinte> = { ACTIF: 'vert', SUSPENDU: 'ambre', DESACTIVE: 'brique' }

interface Detail {
  utilisateur: UtilisateurVue
  roles: AttributionVue[]
  photoVersion: number | null
  /** Mutation dont les rôles restent à vérifier, s'il y en a une. */
  revue?: { depuis: string; ancienneDirection: string | null; entitesDirigees: string[] } | null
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

  // Exécute une action sur le compte, affiche le résultat et recharge la fiche.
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

  const aujourdhui = aujourdhuiIso()
  const rolesActifs = donnees.roles.filter((a) => !a.retiree && !(a.dateFin !== null && a.dateFin < aujourdhui))
  const actif = u.statut !== 'DESACTIVE'

  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/administration/comptes">Comptes</Link>
        <span>{u.identifiant}</span>
      </nav>
      <header className={`profil-agent compte-statut-${u.statut.toLowerCase()}`}>
        <div className="profil-banniere" aria-hidden="true" />
        <div className="profil-corps">
          <div className="profil-photo">
            <ChoixPhoto
              id={u.id}
              prenom={u.prenom}
              nom={u.nom}
              version={donnees.photoVersion}
              url={`/api/utilisateurs/${u.id}/photo`}
              modifiable={gerer && actif}
              onModifiee={recharger}
            />
          </div>
          <div className="profil-identite">
            <div className="profil-pastilles">
              <span className={`pastille pastille-compte-${u.statut.toLowerCase()}`}>
                <span className="point" aria-hidden="true" />
                {LIBELLES_STATUT[u.statut]}
              </span>
              {u.verrouille && <span className="pastille pastille-attente">Verrouillé temporairement</span>}
              {u.doitChangerMotDePasse && <span className="pastille pastille-attente">Mot de passe provisoire</span>}
              {u.dossierPersonnel && <span className="pastille pastille-emploi">Dossier {u.dossierPersonnel}</span>}
            </div>
            <h1 className="profil-nom">
              {u.prenom} <span className="profil-nom-famille">{u.nom}</span>
            </h1>
            <div className="profil-poste">
              <Icone nom="mallette" taille={16} />
              {u.fonction || <span className="non-renseigne">Fonction non renseignée</span>}
              {u.directionLibelle && <span className="discret"> · {u.directionLibelle}</span>}
            </div>
            <div className="profil-contacts">
              {u.telephone && (
                <a href={`tel:${u.telephone.replace(/\s/g, '')}`}>
                  <Icone nom="telephone" taille={16} /> {u.telephone}
                </a>
              )}
              {u.courriel && (
                <a href={`mailto:${u.courriel}`}>
                  <Icone nom="courriel" taille={16} /> {u.courriel}
                </a>
              )}
            </div>
          </div>
          {gerer && actif && (
            <div className="profil-actions">
              {!u.dossierPersonnel && <button onClick={() => setEdition(true)}>Modifier</button>}
              {u.dossierPersonnel && <button onClick={() => setChangementPoste(true)}>Changer le poste</button>}
            </div>
          )}
        </div>
        <dl className="profil-tuiles">
          <Tuile libelle="Identifiant" icone="cle" teinte="bleu">
            {u.identifiant}
          </Tuile>
          <Tuile libelle="Statut" icone="valide" teinte={TEINTE_STATUT[u.statut]}>
            {LIBELLES_STATUT[u.statut]}
          </Tuile>
          <Tuile libelle="Double authentification" icone="bouclier" teinte={u.doubleAuthentification ? 'vert' : 'ambre'}>
            {u.doubleAuthentification ? 'Activée' : 'Non activée'}
          </Tuile>
          <Tuile libelle="Rôles actifs" icone="utilisateurs" teinte="violet">
            {rolesActifs.length}
          </Tuile>
          <Tuile libelle="Dernière connexion" icone="horloge" teinte="sarcelle">
            {dateHeureFr(u.derniereConnexion) || 'Jamais'}
          </Tuile>
        </dl>
      </header>

      {u.dossierPersonnel && (
        <Intro icone="dossier" teinte="violet" titre={`Fiche tenue par le dossier du personnel ${u.dossierPersonnel}`}>
          Le nom, le rattachement, le courriel et le téléphone se modifient dans le dossier, par la RH, et le compte suit.
          Le poste peut aussi être changé ici : il est alors écrit dans le dossier.
        </Intro>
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

      <div className="grille-cartes">
        <CarteFiche titre="Identité et rattachement" icone="personne" teinte="bleu" sousTitre="Qui est derrière ce compte">
          <Ligne libelle="Nom">{`${u.prenom} ${u.nom}`}</Ligne>
          <Ligne libelle="Fonction">{u.fonction}</Ligne>
          <Ligne libelle="Rattachement">{u.directionLibelle}</Ligne>
          <Ligne libelle="Courriel">{u.courriel}</Ligne>
          <Ligne libelle="Téléphone">{u.telephone}</Ligne>
          <Ligne libelle="Dossier du personnel">{u.dossierPersonnel}</Ligne>
        </CarteFiche>
        <CarteFiche titre="Connexion et sécurité" icone="bouclier" teinte="brique" sousTitre="Comment l'agent se connecte">
          <Ligne libelle="Identifiant">
            <code>{u.identifiant}</code>
          </Ligne>
          <Ligne libelle="Source">{u.sourceAuth === 'LOCAL' ? 'Compte local' : 'Active Directory'}</Ligne>
          <Ligne libelle="Statut">
            {LIBELLES_STATUT[u.statut]}
            {u.verrouille && ' · verrouillé temporairement'}
            {u.doitChangerMotDePasse && ' · mot de passe provisoire'}
          </Ligne>
          <Ligne libelle="Double authentification">{u.doubleAuthentification ? 'Activée' : 'Non activée'}</Ligne>
          <Ligne libelle="Dernière connexion">{dateHeureFr(u.derniereConnexion) || 'Jamais'}</Ligne>
        </CarteFiche>
        {gerer && actif && (
          <CarteFiche
            titre="Actions de l'administrateur"
            icone="reglages"
            teinte="ambre"
            sousTitre="Chaque action est inscrite au journal"
            libre
          >
            <div className="actions-compte">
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
                  <Icone nom="cle" taille={18} />
                  Réinitialiser le mot de passe
                </button>
              )}
              {u.verrouille && (
                <button className="secondaire" onClick={() => agir(() => api.post(`/api/utilisateurs/${u.id}/deverrouillage`), 'Compte débloqué.')}>
                  <Icone nom="valide" taille={18} />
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
                  <Icone nom="bouclier" taille={18} />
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
                  <Icone nom="personne" taille={18} />
                  Voir comme cet agent
                </button>
              )}
              {!soiMeme && u.statut === 'ACTIF' && (
                <button className="secondaire" onClick={() => changerStatut('SUSPENDU', 'Suspension')}>
                  <Icone nom="horloge" taille={18} />
                  Suspendre
                </button>
              )}
              {u.statut === 'SUSPENDU' && (
                <button className="secondaire" onClick={() => changerStatut('ACTIF', 'Réactivation')}>
                  <Icone nom="valide" taille={18} />
                  Réactiver
                </button>
              )}
              {!soiMeme && (
                <button className="danger" onClick={() => changerStatut('DESACTIVE', 'Désactivation')}>
                  <Icone nom="alerte" taille={18} />
                  Désactiver (départ)
                </button>
              )}
            </div>
          </CarteFiche>
        )}
      </div>

      <CarteFiche
        titre="Rôles"
        icone="utilisateurs"
        teinte="violet"
        sousTitre={`${rolesActifs.length} actif${rolesActifs.length > 1 ? 's' : ''} sur ${donnees.roles.length}`}
        actions={modifierRoles && actif && <button onClick={() => setAjoutRole(true)}>Attribuer un rôle</button>}
        libre
        className="carte-roles"
      >
        {attribuer && soiMeme && (
          <p className="discret">Vos propres rôles ne peuvent être modifiés que par un autre administrateur.</p>
        )}
        {donnees.revue && rolesActifs.length > 0 && (
          <Intro
            icone="alerte"
            teinte="ambre"
            titre={`Rôles à revoir : mutation${donnees.revue.ancienneDirection ? ` de ${donnees.revue.ancienneDirection}` : ''} à ${u.directionLibelle} le ${dateHeureFr(donnees.revue.depuis).slice(0, 10)}`}
          >
            <p>Retirez les rôles qui ne servent plus à son nouveau poste, puis confirmez ceux qui restent.</p>
            {donnees.revue.entitesDirigees.length > 0 && (
              <p>
                Toujours responsable dans l'<Link to="/administration/organigramme">organigramme</Link> :{' '}
                {donnees.revue.entitesDirigees.join(', ')}.
              </p>
            )}
            {modifierRoles && (
              <button
                className="secondaire"
                onClick={() =>
                  agir(() => api.post(`/api/utilisateurs/${u.id}/roles/revue`), 'Rôles vérifiés : ceux qui restent sont gardés.')
                }
              >
                Garder les rôles qui restent
              </button>
            )}
          </Intro>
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
              const echue = a.dateFin !== null && a.dateFin < aujourdhui
              const inactive = a.retiree || echue
              return (
                <tr key={a.id} className={inactive ? 'retiree' : ''}>
                  <td>
                    <strong>{a.roleLibelle}</strong>
                  </td>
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
      </CarteFiche>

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

/** Attribution d'un rôle au compte, sur une entité ou sur toute l'ARCA, avec des dates. */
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
        <Intro icone="utilisateurs" teinte="violet">
          Le rôle donne ses permissions sur la portée choisie. L'attribution est notifiée à la Direction générale et à
          l'audit interne.
        </Intro>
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
        <Intro icone="mallette" teinte="violet" titre={`${compte.prenom} ${compte.nom}`}>
          {compte.fonction ? `Poste actuel : ${compte.fonction}.` : "Aucun poste n'est encore renseigné."}
        </Intro>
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
