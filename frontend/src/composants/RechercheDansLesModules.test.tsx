import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import PiecesMaintenance from '../patrimoine/PiecesMaintenance.tsx'
import type { Maintenance } from '../patrimoine/types.ts'
import type { Entretien } from '../vehicules/types.ts'
import PiecesEntretien from '../vehicules/PiecesEntretien.tsx'

/** Recherche au-dessus des listes et champ unique dans les formulaires, vérifiés dans plusieurs modules. */

const articles = [{ id: 8, code: 'FIL-1', libelle: 'Filtre à huile', unite: 'pièce' }]

it.each([
  ['vehicules/entretiens/3/pieces', 'vehicules/articles', <PiecesEntretien key="entretien" entretien={{ id: 3 } as Entretien} gerer onFermer={() => {}} />],
  [
    'patrimoine/maintenances/3/pieces',
    'patrimoine/articles',
    <PiecesMaintenance key="maintenance" maintenance={{ id: 3 } as Maintenance} gerer onFermer={() => {}} />,
  ],
])("demande une pièce avec un seul champ pour l'article (%s)", async (pieces, recherche, ecran) => {
  const appels = serveurFactice({
    [`GET /api/${pieces}`]: () => ({ corps: [] }),
    [`GET /api/${pieces}?v=0`]: () => ({ corps: [] }),
    [`GET /api/${pieces}?v=1`]: () => ({ corps: [] }),
    [`GET /api/${recherche}?q=`]: () => ({ corps: articles }),
    [`GET /api/${recherche}?q=fil`]: () => ({ corps: articles }),
    [`POST /api/${pieces}`]: () => ({ statut: 201 }),
  })
  const u = userEvent.setup()
  render(ecran)
  await screen.findByText(/Aucune pièce demandée/)
  expect(screen.queryByRole('searchbox')).not.toBeInTheDocument()
  await u.type(screen.getByRole('combobox', { name: /Article/ }), 'fil')
  await u.click(await screen.findByRole('option', { name: /Filtre à huile/ }))
  await u.click(screen.getByRole('button', { name: /Demander/ }))
  await waitFor(() => expect(appels.find((a) => a.cle === `POST /api/${pieces}`)?.corps).toEqual({ articleId: 8, quantite: 1 }))
})

it("cherche un agent au-dessus de la liste des congés, pas dans « Mes demandes »", async () => {
  // Demande de congé d'essai.
  const demande = (id: number, agent: string) => ({
    id,
    agent,
    matricule: `M-00${id}`,
    direction: 'Comptabilité',
    type: 'Congé annuel',
    dateDebut: '2026-12-01',
    dateFin: '2026-12-04',
    joursOuvrables: 4,
    statut: 'ACCORDEE',
    etapeEnAttente: null,
  })
  serveurFactice({
    'GET /api/auth/session': () => ({
      corps: {
        connecte: true,
        etape: null,
        utilisateur: { id: 7, identifiant: 'drh', nomComplet: 'DRH', directionId: 4, roles: [], permissions: ['RH_CONGE_SAISIR_POUR_AUTRUI'] },
        dureeInactiviteMax: 1800,
      },
    }),
    'GET /api/rh/conges?vue=MES_DEMANDES': () => ({ corps: [demande(1, 'Marie Pierre')] }),
    'GET /api/rh/conges?vue=TOUTES': () => ({ corps: [demande(1, 'Marie Pierre'), demande(2, 'René Joseph')] }),
  })
  const u = userEvent.setup()
  render(
    <MemoryRouter initialEntries={['/rh/conges']}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
  await screen.findByRole('link', { name: 'Marie Pierre' })
  expect(screen.queryByLabelText('Rechercher un agent')).not.toBeInTheDocument()
  await u.click(screen.getByRole('tab', { name: 'Toutes' }))
  await u.type(await screen.findByLabelText('Rechercher un agent'), 'rene')
  expect(screen.getByRole('link', { name: 'René Joseph' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Marie Pierre' })).not.toBeInTheDocument()
})
