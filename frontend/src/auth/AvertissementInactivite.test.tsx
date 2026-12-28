import { act, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import { FournisseurAuth } from './ContexteAuth.tsx'

/** Avertissement avant la déconnexion pour inactivité. */

const CONNECTE = {
  connecte: true,
  etape: null,
  utilisateur: { id: 1, identifiant: 'a', nomComplet: 'Marie Joseph', directionId: 1, roles: [], permissions: [] },
  dureeInactiviteMax: 1800,
}

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

it("prévient avant l'expiration puis renvoie à la connexion", async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: CONNECTE }),
    'POST /api/auth/deconnexion': () => ({ statut: 204 }),
  })
  render(
    <MemoryRouter>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
  await screen.findByRole('heading', { name: 'Bienvenue, Marie Joseph' })

  await act(async () => {
    await vi.advanceTimersByTimeAsync(29 * 60 * 1000)
  })
  expect(screen.getByRole('alertdialog')).toHaveTextContent('Votre session va expirer')

  await act(async () => {
    await vi.advanceTimersByTimeAsync(2 * 60 * 1000)
  })
  expect(await screen.findByRole('heading', { name: 'Connexion' })).toBeInTheDocument()
  expect(screen.getByText(/session a expiré/)).toBeInTheDocument()
})
