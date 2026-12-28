import { useEffect, useRef, useState, type FormEvent } from 'react'
import QRCode from 'qrcode'
import { api, ErreurApi } from '../api/client.ts'
import { useAuth } from './useAuth.ts'
import type { EtatSession } from './types.ts'
import { ChampMotDePasse } from '../composants/ChampMotDePasse'

/** Écran de connexion : affiche l'étape attendue par le serveur. */
export default function PageConnexion() {
  const { etat, message } = useAuth()
  return (
    <div className="page-connexion">
      <div className="carte-connexion">
        <div className="marque">
          <img className="marque-sceau" src="/logo/arca-sceau.svg" alt="Sceau de l'ARCA" width="112" height="112" />
          <span className="marque-sigle">SIGA</span>
          <span>Système intégré de gestion de l'ARCA</span>
        </div>
        {message && <p className="alerte alerte-info">{message}</p>}
        {etat.etape === 'MOT_DE_PASSE_A_CHANGER' && <ChangementMotDePasse />}
        {etat.etape === 'TOTP_A_CONFIGURER' && <ConfigurationTotp />}
        {etat.etape === 'TOTP_A_SAISIR' && <SaisieCode jours={etat.appareilConfianceJours ?? null} />}
        {etat.etape === null && <FormulaireConnexion />}
      </div>
    </div>
  )
}

/** Envoi commun aux étapes de la connexion : erreur, attente et état de session reçu en réponse. */
function useEnvoi() {
  const { mettreAJour } = useAuth()
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  const envoyer = async (url: string, corps: unknown) => {
    setErreur(null)
    setEnCours(true)
    try {
      mettreAJour(await api.post<EtatSession>(url, corps))
    } catch (e) {
      setErreur(e instanceof ErreurApi ? e.message : 'Une erreur est survenue.')
    } finally {
      setEnCours(false)
    }
  }
  return { erreur, enCours, envoyer }
}

/** Première étape : identifiant et mot de passe. */
function FormulaireConnexion() {
  const [identifiant, setIdentifiant] = useState('')
  const [motDePasse, setMotDePasse] = useState('')
  const { erreur, enCours, envoyer } = useEnvoi()

  const soumettre = (e: FormEvent) => {
    e.preventDefault()
    envoyer('/api/auth/connexion', { identifiant, motDePasse })
  }

  return (
    <form onSubmit={soumettre}>
      <h1>Connexion</h1>
      <label>
        Identifiant
        <input
          value={identifiant}
          onChange={(e) => setIdentifiant(e.target.value)}
          autoComplete="username"
          autoFocus
          required
        />
      </label>
      <label>
        Mot de passe
        <ChampMotDePasse
          value={motDePasse}
          onChange={(e) => setMotDePasse(e.target.value)}
          autoComplete="current-password"
          required
        />
      </label>
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <button type="submit" disabled={enCours}>
        Se connecter
      </button>
      <p className="aide">Mot de passe oublié : adressez-vous à l'administrateur de la plateforme.</p>
    </form>
  )
}

/** Remplacement du mot de passe provisoire, saisi deux fois. */
function ChangementMotDePasse() {
  const [nouveau, setNouveau] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [ecart, setEcart] = useState(false)
  const { erreur, enCours, envoyer } = useEnvoi()

  const soumettre = (e: FormEvent) => {
    e.preventDefault()
    if (nouveau !== confirmation) {
      setEcart(true)
      return
    }
    setEcart(false)
    envoyer('/api/auth/mot-de-passe', { nouveau })
  }

  return (
    <form onSubmit={soumettre}>
      <h1>Choisissez votre mot de passe</h1>
      <p>
        Vous vous connectez avec un mot de passe provisoire. Choisissez un mot de passe personnel
        d'au moins 8 caractères, avec au moins une lettre et un chiffre.
      </p>
      <label>
        Nouveau mot de passe
        <ChampMotDePasse
          value={nouveau}
          onChange={(e) => setNouveau(e.target.value)}
          autoComplete="new-password"
          autoFocus
          required
        />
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
      {ecart && <p className="alerte alerte-erreur" role="alert">Les deux saisies ne sont pas identiques.</p>}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <button type="submit" disabled={enCours}>
        Enregistrer
      </button>
    </form>
  )
}

/** Champ du code à 6 chiffres ; tout autre caractère est ignoré. */
function ChampCode({ code, setCode }: { code: string; setCode: (c: string) => void }) {
  return (
    <label>
      Code à 6 chiffres
      <input
        value={code}
        onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
        inputMode="numeric"
        autoComplete="one-time-code"
        pattern="\d{6}"
        autoFocus
        required
      />
    </label>
  )
}

/** Saisie du code ; « se souvenir de cet appareil » n'apparaît que si le serveur le permet. */
function SaisieCode({ jours }: { jours: number | null }) {
  const [code, setCode] = useState('')
  const [seSouvenir, setSeSouvenir] = useState(false)
  const { erreur, enCours, envoyer } = useEnvoi()
  const soumettre = (e: FormEvent) => {
    e.preventDefault()
    envoyer('/api/auth/totp/verification', jours ? { code, seSouvenir } : { code })
  }
  return (
    <form onSubmit={soumettre}>
      <h1>Double authentification</h1>
      <p>Saisissez le code affiché par votre application d'authentification.</p>
      <ChampCode code={code} setCode={setCode} />
      {jours && (
        <label className="case">
          <input type="checkbox" checked={seSouvenir} onChange={(e) => setSeSouvenir(e.target.checked)} />
          Se souvenir de cet appareil pendant {jours} jours (le mot de passe restera demandé)
        </label>
      )}
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <button type="submit" disabled={enCours || code.length !== 6}>
        Valider
      </button>
    </form>
  )
}

/** Première activation de la double authentification : QR code à scanner, puis code à confirmer. */
function ConfigurationTotp() {
  const [config, setConfig] = useState<{ secret: string; uri: string } | null>(null)
  const [image, setImage] = useState<string | null>(null)
  const [erreurConfig, setErreurConfig] = useState<string | null>(null)
  const [code, setCode] = useState('')
  const { erreur, enCours, envoyer } = useEnvoi()
  const demande = useRef(false)

  useEffect(() => {
    if (demande.current) return
    demande.current = true
    api
      .post<{ secret: string; uri: string }>('/api/auth/totp/configuration')
      .then(async (c) => {
        setConfig(c)
        setImage(await QRCode.toDataURL(c.uri, { margin: 1, width: 200 }))
      })
      .catch((e) => setErreurConfig(e instanceof ErreurApi ? e.message : 'Une erreur est survenue.'))
  }, [])

  const soumettre = (e: FormEvent) => {
    e.preventDefault()
    envoyer('/api/auth/totp/activation', { code })
  }

  return (
    <form onSubmit={soumettre}>
      <h1>Double authentification</h1>
      <p>
        Votre compte d'administration exige un code à 6 chiffres à chaque connexion. Installez une
        application d'authentification (Google Authenticator, Microsoft Authenticator…) sur votre
        téléphone, puis scannez ce code QR.
      </p>
      {erreurConfig && <p className="alerte alerte-erreur" role="alert">{erreurConfig}</p>}
      {image && <img className="qr" src={image} alt="Code QR à scanner avec l'application" />}
      {config && (
        <p className="aide">
          Saisie manuelle de la clé : <code>{config.secret.match(/.{1,4}/g)?.join(' ')}</code>
        </p>
      )}
      <ChampCode code={code} setCode={setCode} />
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <button type="submit" disabled={enCours || !config || code.length !== 6}>
        Activer
      </button>
    </form>
  )
}
