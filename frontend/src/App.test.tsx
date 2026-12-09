import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from './App.tsx'
import { FournisseurAuth } from './auth/ContexteAuth.tsx'
import { serveurFactice } from './test/serveurFactice.ts'

const CONNECTE = {
  connecte: true,
  etape: null,
  utilisateur: {
    id: 1,
    identifiant: 'jdupont',
    nomComplet: 'Jean Dupont',
    directionId: 1,
    roles: [],
    permissions: [],
  },
  dureeInactiviteMax: 1800,
}
const DECONNECTE = { connecte: false, etape: null, utilisateur: null, dureeInactiviteMax: null }

function afficher(chemin = '/') {
  render(
    <MemoryRouter initialEntries={[chemin]}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('App', () => {
  it("affiche l'écran de connexion sans session", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: DECONNECTE }) })
    afficher()
    expect(await screen.findByRole('heading', { name: 'Connexion' })).toBeInTheDocument()
  })

  it("affiche l'accueil et le menu quand la session est ouverte", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: CONNECTE }) })
    afficher()
    expect(await screen.findByRole('heading', { name: 'Bienvenue, Jean Dupont' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu principal' })).toBeInTheDocument()
  })

  it('affiche une page introuvable pour une adresse inconnue', async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: CONNECTE }) })
    afficher('/inconnue')
    expect(await screen.findByRole('heading', { name: 'Page introuvable' })).toBeInTheDocument()
  })

  it('se déconnecte', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: CONNECTE }),
      'POST /api/auth/deconnexion': () => ({ statut: 204 }),
    })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }))
    expect(await screen.findByRole('heading', { name: 'Connexion' })).toBeInTheDocument()
    expect(appels.map((a) => a.cle)).toContain('POST /api/auth/deconnexion')
  })
})
