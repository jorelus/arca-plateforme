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

afterEach(() => {
  vi.unstubAllGlobals()
  window.localStorage.clear()
})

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

  it("masque et réaffiche le menu sur ordinateur, et s'en souvient", async () => {
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: CONNECTE }) })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Masquer le menu' }))
    expect(document.querySelector('.gabarit')).toHaveClass('menu-reduit')
    expect(window.localStorage.getItem('siga.menuReduit')).toBe('1')
    await userEvent.click(screen.getByRole('button', { name: 'Afficher le menu' }))
    expect(document.querySelector('.gabarit')).not.toHaveClass('menu-reduit')
  })

  it('ouvre le menu en tiroir sur téléphone et le referme après le choix d\'une page', async () => {
    vi.stubGlobal('matchMedia', (requete: string) => ({ matches: requete.includes('max-width'), media: requete }))
    serveurFactice({ 'GET /api/auth/session': () => ({ corps: CONNECTE }) })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Afficher le menu' }))
    expect(document.querySelector('.gabarit')).toHaveClass('tiroir-ouvert')
    await userEvent.click(screen.getByRole('link', { name: "Organigramme de l'ARCA" }))
    expect(document.querySelector('.gabarit')).not.toHaveClass('tiroir-ouvert')
    await userEvent.click(screen.getByRole('button', { name: 'Afficher le menu' }))
    await userEvent.keyboard('{Escape}')
    expect(document.querySelector('.gabarit')).not.toHaveClass('tiroir-ouvert')
  })
})
