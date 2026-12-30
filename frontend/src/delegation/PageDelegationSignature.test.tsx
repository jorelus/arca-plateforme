import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { aujourdhuiIso } from '../composants/outils.ts'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { VueDelegations } from './PageDelegationSignature.tsx'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

const vue = (peutDeleguer: boolean): VueDelegations => ({
  dga: [{ id: 9, nom: 'Marie Pierre' }],
  peutDeleguer,
  objets: [
    {
      code: 'RH_CONGE_DECIDER',
      nom: 'Congés',
      delegation: {
        id: 12, objet: 'Congés', beneficiaire: 'Marie Pierre', du: '2026-12-01', au: '2026-12-31', absence: "Mission à l'étranger",
        publication: 'Le Moniteur n° 12', precisions: 'Dix jours au plus', enVigueur: true, accordeePar: 'Luc Jean',
        accordeeLe: '2026-12-01T14:00:00Z', retireePar: null, retireeLe: null,
      },
    },
    { code: 'VEHICULES_REPARATION_DECIDER', nom: 'Réparations de véhicules', delegation: null },
  ],
  historique: [],
})

function afficher() {
  render(
    <MemoryRouter initialEntries={['/delegation-signature']}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('Délégation de signature', () => {
  it('laisse le DG déléguer une affaire courante et en retirer une autre', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_SIGNATURE_LIRE', 'SOCLE_SIGNATURE_DELEGUER']) }),
      'GET /api/delegation-signature': () => ({ corps: vue(true) }),
      'POST /api/delegation-signature': () => ({ statut: 204 }),
      'DELETE /api/delegation-signature/12': () => ({ statut: 204 }),
    })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Déléguer : Réparations de véhicules' }))
    const fenetre = within(await screen.findByRole('dialog', { name: 'Déléguer ma signature' }))
    // Ce qui est déjà délégué n'est pas proposé.
    expect(fenetre.queryByRole('checkbox', { name: 'Congés' })).not.toBeInTheDocument()
    expect(fenetre.getByRole('checkbox', { name: 'Réparations de véhicules' })).toBeChecked()
    expect(fenetre.getByLabelText(/Au \(inclus\)/)).toBeRequired()
    fireEvent.change(fenetre.getByLabelText(/Au \(inclus\)/), { target: { value: '2099-01-09' } })
    await userEvent.type(fenetre.getByRole('textbox', { name: /Raison/ }), 'Congé')
    await userEvent.type(fenetre.getByRole('textbox', { name: /Journal officiel/ }), 'Le Moniteur n° 3')
    await userEvent.click(fenetre.getByRole('button', { name: 'Déléguer' }))
    await waitFor(() =>
      expect(appels.find((a) => a.cle === 'POST /api/delegation-signature')?.corps).toEqual({
        beneficiaireId: 9, objets: ['VEHICULES_REPARATION_DECIDER'], du: aujourdhuiIso(), au: '2099-01-09', absence: 'Congé',
        publication: 'Le Moniteur n° 3', precisions: null,
      }),
    )
    await userEvent.click(await screen.findByRole('button', { name: 'Retirer : Congés' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Retirer' }))
    expect(await screen.findByText('Congés : le DG signe seul de nouveau.')).toBeInTheDocument()
  })

  it("montre au DGA ce qu'il peut signer, sans bouton", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_SIGNATURE_LIRE']) }),
      'GET /api/delegation-signature': () => ({ corps: vue(false) }),
    })
    afficher()
    expect(await screen.findByText(/Dix jours au plus/)).toBeInTheDocument()
    expect(screen.getByText('Le DG seul')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Déléguer|Retirer/ })).not.toBeInTheDocument()
  })
})
