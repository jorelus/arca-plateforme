import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import { CarteRemuneration } from './Remuneration.tsx'
import type { AgentDetail } from './types.ts'

/** Rémunération d'essai. */
const agent = {
  salaireMensuel: 45000,
  carteNumero: '4000123412341234',
  carteBanque: 'Unibank',
  carteMontant: 7500.5,
  primes: [{ libelle: 'Transport', montant: 2500, periodicite: 'MENSUELLE' }],
} as AgentDetail

afterEach(() => vi.unstubAllGlobals())

describe('Rémunération du dossier', () => {
  it('masque le numéro de la carte tant qu’on ne demande pas à le voir', async () => {
    const u = userEvent.setup()
    render(<CarteRemuneration agent={agent} masquee={false} />)
    expect(screen.getByText(/^45\s000,00 HTG$/)).toBeInTheDocument()
    expect(screen.getByText(/7\s500,50 HTG par mois/)).toBeInTheDocument()
    expect(screen.getByText(/Transport : 2\s500,00 HTG/)).toBeInTheDocument()
    expect(screen.getByText('•••• 1234')).toBeInTheDocument()
    expect(screen.queryByText('4000 1234 1234 1234')).not.toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Afficher le numéro' }))
    expect(screen.getByText('4000 1234 1234 1234')).toBeInTheDocument()
  })

  it('envoie le salaire, la carte et les primes à la création du dossier', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({
        corps: {
          connecte: true,
          etape: null,
          utilisateur: { id: 7, identifiant: 'rh', nomComplet: 'RH', directionId: 4, roles: [], permissions: ['RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER'] },
          dureeInactiviteMax: 1800,
        },
      }),
      'GET /api/rh/agents?page=0': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'GET /api/rh/entites': () => ({ corps: [{ id: 4, code: 'CPT', libelle: 'Comptabilité', type: 'SERVICE', parentId: null }] }),
      'GET /api/rh/referentiels': () => ({ corps: { communes: [], banques: [{ code: 'UNIBANK', libelle: 'Unibank' }] } }),
      'POST /api/rh/agents': () => ({ statut: 400, corps: { detail: 'Arrêt du test.' } }),
    })
    const u = userEvent.setup()
    render(
      <MemoryRouter initialEntries={['/rh/personnel']}>
        <FournisseurAuth>
          <App />
        </FournisseurAuth>
      </MemoryRouter>,
    )
    await u.click(await screen.findByRole('button', { name: 'Nouveau dossier' }))
    const f = within(screen.getByRole('dialog'))
    await u.type(f.getByLabelText('Nom'), 'Jean')
    await u.type(f.getByLabelText('Prénom'), 'Luc')
    await f.findByRole('option', { name: 'Comptabilité' })
    await u.selectOptions(f.getByLabelText('Affectation'), '4')
    await u.type(f.getByLabelText("Date d'entrée à l'ARCA"), '2026-01-05')
    await u.type(f.getByLabelText('Salaire mensuel brut (HTG)'), '45000')
    await u.selectOptions(f.getByLabelText('Banque de la carte'), 'UNIBANK')
    await u.type(f.getByLabelText('Numéro de la carte'), '4000123412341234')
    expect(f.getByLabelText('Numéro de la carte')).toHaveValue('4000 1234 1234 1234')
    await u.type(f.getByLabelText('Versement mensuel (HTG)'), '7500.50')
    await u.click(f.getByRole('button', { name: 'Ajouter une prime' }))
    await u.type(f.getByLabelText('Intitulé de la prime'), 'Responsabilité')
    await u.type(f.getByLabelText('Montant (HTG)'), '5000')
    await u.selectOptions(f.getByLabelText('Périodicité'), 'ANNUELLE')
    await u.click(f.getByRole('button', { name: 'Enregistrer' }))
    await screen.findByText('Arrêt du test.')
    expect(appels.find((a) => a.cle === 'POST /api/rh/agents')?.corps).toMatchObject({
      salaireMensuel: 45000,
      carteNumero: '4000123412341234',
      carteBanqueCode: 'UNIBANK',
      carteMontant: 7500.5,
      primes: [{ libelle: 'Responsabilité', montant: 5000, periodicite: 'ANNUELLE' }],
    })
  })
})
