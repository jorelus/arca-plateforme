import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { aujourdhuiIso } from '../composants/outils.ts'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { PouvoirsDga } from './PagePouvoirsDga.tsx'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

const pouvoirs = (peutAutoriser: boolean): PouvoirsDga => ({
  dga: ['Marie Pierre'],
  peutAutoriser,
  pouvoirs: [
    {
      code: 'RH_CONGE_DECIDER',
      nom: 'Congés',
      autorisation: {
        id: 12, pouvoir: 'Congés', du: '2026-12-01', au: null, limites: 'Dix jours au plus', enVigueur: true,
        accordeePar: 'Luc Jean', accordeeLe: '2026-12-01T14:00:00Z', retireePar: null, retireeLe: null,
      },
    },
    { code: 'RH_PRET_DECIDER', nom: 'Prêts internes', autorisation: null },
  ],
  historique: [],
})

function afficher() {
  render(
    <MemoryRouter initialEntries={['/pouvoirs-dga']}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('Pouvoirs du DGA', () => {
  it('laisse le DG autoriser un pouvoir et en retirer un autre', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_DGA_LIRE', 'SOCLE_DGA_AUTORISER']) }),
      'GET /api/pouvoirs-dga': () => ({ corps: pouvoirs(true) }),
      'POST /api/pouvoirs-dga': () => ({ statut: 204 }),
      'DELETE /api/pouvoirs-dga/12': () => ({ statut: 204 }),
    })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Autoriser : Prêts internes' }))
    const fenetre = within(await screen.findByRole('dialog', { name: 'Autoriser le DGA à décider' }))
    // Ce qui est déjà autorisé n'est pas proposé.
    expect(fenetre.queryByRole('checkbox', { name: 'Congés' })).not.toBeInTheDocument()
    expect(fenetre.getByRole('checkbox', { name: 'Prêts internes' })).toBeChecked()
    await userEvent.type(fenetre.getByRole('textbox', { name: /Limites/ }), 'Aucune')
    await userEvent.click(fenetre.getByRole('button', { name: 'Autoriser' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'POST /api/pouvoirs-dga')?.corps).toEqual({
        pouvoirs: ['RH_PRET_DECIDER'], du: aujourdhuiIso(), au: null, limites: 'Aucune',
      }),
    )
    await userEvent.click(await screen.findByRole('button', { name: 'Retirer : Congés' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Retirer' }))
    expect(await screen.findByText('Congés : le DG décide seul de nouveau.')).toBeInTheDocument()
  })

  it('montre au DGA ses pouvoirs et leurs limites, sans bouton', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_DGA_LIRE']) }),
      'GET /api/pouvoirs-dga': () => ({ corps: pouvoirs(false) }),
    })
    afficher()
    expect(await screen.findByText('Dix jours au plus')).toBeInTheDocument()
    expect(screen.getByText('Le DG seul')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Autoriser|Retirer/ })).not.toBeInTheDocument()
  })
})
