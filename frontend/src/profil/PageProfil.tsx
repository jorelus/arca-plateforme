import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import type { AttributionVue, UtilisateurVue } from '../administration/types.ts'
import ChoixPhoto from '../composants/ChoixPhoto.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { ChampMotDePasse } from '../composants/ChampMotDePasse'

interface Profil {
  utilisateur: UtilisateurVue
  roles: AttributionVue[]
  permissions: string[]
  photoVersion: number | null
}

/** Mon profil : fiche, rôles en cours ou à venir, changement du mot de passe (SOC-13). */
export default function PageProfil() {
  const { donnees, erreur, recharger } = useDonnees<Profil>('/api/profil')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p>Chargement…</p>
  const u = donnees.utilisateur

  return (
    <section>
      <h1>Mon profil</h1>
      <ChoixPhoto
        id={u.id}
        prenom={u.prenom}
        nom={u.nom}
        version={donnees.photoVersion}
        url="/api/profil/photo"
        modifiable
        onModifiee={recharger}
      />
      <dl className="fiche">
        <dt>Nom</dt>
        <dd>
          {u.prenom} {u.nom}
        </dd>
        <dt>Identifiant</dt>
        <dd>{u.identifiant}</dd>
        <dt>Fonction</dt>
        <dd>{u.fonction}</dd>
        <dt>Rattachement</dt>
        <dd>{u.directionLibelle}</dd>
        <dt>Courriel</dt>
        <dd>{u.courriel}</dd>
        <dt>Double authentification</dt>
        <dd>{u.doubleAuthentification ? 'Activée' : 'Non activée'}</dd>
      </dl>

      <h2>Mes rôles</h2>
      <table className="tableau">
        <thead>
          <tr>
            <th>Rôle</th>
            <th>Portée</th>
            <th>Période</th>
          </tr>
        </thead>
        <tbody>
          {donnees.roles.map((a) => (
            <tr key={a.id}>
              <td>{a.roleLibelle}</td>
              <td>{a.directionLibelle ?? "Toute l'ARCA"}</td>
              <td>
                du {dateFr(a.dateDebut)}
                {a.dateFin ? ` au ${dateFr(a.dateFin)}` : ', sans fin'}
              </td>
            </tr>
          ))}
          {donnees.roles.length === 0 && (
            <tr>
              <td colSpan={3} className="discret">
                Aucun rôle pour le moment.
              </td>
            </tr>
          )}
        </tbody>
      </table>

      {u.sourceAuth === 'LOCAL' && <ChangementMotDePasse />}
    </section>
  )
}

/** Changement du mot de passe par l'agent lui-même. */
function ChangementMotDePasse() {
  const [ancien, setAncien] = useState('')
  const [nouveau, setNouveau] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [succes, setSucces] = useState(false)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setSucces(false)
    if (nouveau !== confirmation) {
      setErreur('Les deux saisies ne sont pas identiques.')
      return
    }
    try {
      await api.post('/api/auth/mot-de-passe', { ancien, nouveau })
      setSucces(true)
      setAncien('')
      setNouveau('')
      setConfirmation('')
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <form onSubmit={soumettre} className="formulaire-etroit">
      <h2>Changer mon mot de passe</h2>
      <label>
        Mot de passe actuel
        <ChampMotDePasse value={ancien} onChange={(e) => setAncien(e.target.value)} autoComplete="current-password" required />
      </label>
      <label>
        Nouveau mot de passe
        <ChampMotDePasse value={nouveau} onChange={(e) => setNouveau(e.target.value)} autoComplete="new-password" required />
      </label>
      <label>
        Confirmation
        <ChampMotDePasse
          value={confirmation}
          onChange={(e) => setConfirmation(e.target.value)}
          autoComplete="new-password"
          required
        />
      </label>
      <p className="aide">Au moins 8 caractères, avec au moins une lettre et un chiffre.</p>
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      {succes && <p className="alerte alerte-info" role="status">Mot de passe changé.</p>}
      <button type="submit">Changer le mot de passe</button>
    </form>
  )
}
