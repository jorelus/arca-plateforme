import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import { FournisseurAuth } from './ContexteAuth.tsx'

const DECONNECTE = { connecte: false, etape: null, utilisateur: null, dureeInactiviteMax: null }
/** Réponse du serveur quand il reste une étape à franchir. */
const etape = (e: string) => ({ connecte: false, etape: e, utilisateur: null, dureeInactiviteMax: null })
const CONNECTE = {
  connecte: true,
  etape: null,
  utilisateur: { id: 1, identifiant: 'a', nomComplet: 'Marie Joseph', directionId: 1, roles: [], permissions: [] },
  dureeInactiviteMax: 1800,
}

/** Affiche la page de connexion. */
function afficher() {
  render(
    <MemoryRouter>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('Connexion', () => {
  it("affiche le message d'erreur du serveur", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: DECONNECTE }),
      'POST /api/auth/connexion': () => ({
        statut: 401,
        corps: { detail: 'Identifiant ou mot de passe incorrect.', code: 'ECHEC_CONNEXION' },
      }),
    })
    afficher()
    await userEvent.type(await screen.findByLabelText('Identifiant'), 'mjoseph')
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'faux')
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Identifiant ou mot de passe incorrect.')
  })

  it("l'œil affiche puis masque le mot de passe", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: DECONNECTE }) })
    afficher()
    const champ = await screen.findByLabelText('Mot de passe')
    await userEvent.type(champ, 'Secret-1')
    expect(champ).toHaveAttribute('type', 'password')
    await userEvent.click(screen.getByRole('button', { name: 'Afficher le mot de passe' }))
    expect(champ).toHaveAttribute('type', 'text')
    expect(champ).toHaveValue('Secret-1')
    await userEvent.click(screen.getByRole('button', { name: 'Masquer le mot de passe' }))
    expect(champ).toHaveAttribute('type', 'password')
  })

  it('enchaîne mot de passe provisoire puis accueil', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: DECONNECTE }),
      'POST /api/auth/connexion': () => ({ corps: etape('MOT_DE_PASSE_A_CHANGER') }),
      'POST /api/auth/mot-de-passe': () => ({ corps: CONNECTE }),
    })
    afficher()
    await userEvent.type(await screen.findByLabelText('Identifiant'), 'mjoseph')
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'Provisoire-1')
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))

    expect(await screen.findByRole('heading', { name: 'Choisissez votre mot de passe' })).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Nouveau mot de passe'), 'Personnel-2026')
    await userEvent.type(screen.getByLabelText('Confirmation'), 'Autre-2026')
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('pas identiques')

    await userEvent.clear(screen.getByLabelText('Confirmation'))
    await userEvent.type(screen.getByLabelText('Confirmation'), 'Personnel-2026')
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }))
    expect(await screen.findByRole('heading', { name: 'Bienvenue, Marie Joseph' })).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/auth/mot-de-passe')?.corps).toEqual({ nouveau: 'Personnel-2026' })
  })

  it('demande le code à 6 chiffres', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: etape('TOTP_A_SAISIR') }),
      'POST /api/auth/totp/verification': () => ({ corps: CONNECTE }),
    })
    afficher()
    const champ = await screen.findByLabelText('Code à 6 chiffres')
    await userEvent.type(champ, '12a34 56')
    expect(champ).toHaveValue('123456')
    await userEvent.click(screen.getByRole('button', { name: 'Valider' }))
    expect(await screen.findByRole('heading', { name: 'Bienvenue, Marie Joseph' })).toBeInTheDocument()
  })

  it("propose de se souvenir de l'appareil quand le serveur le permet (démo)", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: { ...etape('TOTP_A_SAISIR'), appareilConfianceJours: 7 } }),
      'POST /api/auth/totp/verification': () => ({ corps: CONNECTE }),
    })
    afficher()
    await userEvent.type(await screen.findByLabelText('Code à 6 chiffres'), '123456')
    await userEvent.click(screen.getByLabelText(/Se souvenir de cet appareil pendant 7 jours/))
    await userEvent.click(screen.getByRole('button', { name: 'Valider' }))
    expect(await screen.findByRole('heading', { name: 'Bienvenue, Marie Joseph' })).toBeInTheDocument()
    expect(appels.find((a) => a.cle === 'POST /api/auth/totp/verification')?.corps).toEqual({ code: '123456', seSouvenir: true })
  })

  it("ne propose pas de se souvenir de l'appareil hors démo", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: etape('TOTP_A_SAISIR') }) })
    afficher()
    await screen.findByLabelText('Code à 6 chiffres')
    expect(screen.queryByLabelText(/Se souvenir de cet appareil/)).not.toBeInTheDocument()
  })

  it("affiche le code QR pour enregistrer l'application", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: etape('TOTP_A_CONFIGURER') }),
      'POST /api/auth/totp/configuration': () => ({
        corps: { secret: 'JBSWY3DPEHPK3PXP', uri: 'otpauth://totp/ARCA:a?secret=JBSWY3DPEHPK3PXP' },
      }),
    })
    afficher()
    expect(await screen.findByText('JBSW Y3DP EHPK 3PXP')).toBeInTheDocument()
  })
})
