import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'

/** Session simulée, avec les permissions voulues. */
const session = (permissions: string[] = []) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'mjoseph', nomComplet: 'Marie Joseph', directionId: 2, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

/** Affiche l'application à l'adresse donnée. */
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

it('affiche les notifications non lues et ouvre leur lien', async () => {
  let lue = false
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session() }),
    'GET /api/notifications': () => ({
      corps: {
        nonLues: lue ? 0 : 1,
        dernieres: [
          {
            id: 3,
            module: 'SOCLE',
            type: 'ROLE_ATTRIBUE',
            titre: 'Nouveau rôle : Auditeur interne',
            message: "Portée : toute l'ARCA.",
            lien: '/profil',
            creeLe: '2026-12-08T15:00:00Z',
            lue,
          },
        ],
      },
    }),
    'POST /api/notifications/3/lue': () => {
      lue = true
      return { statut: 204 }
    },
    'GET /api/profil': () => ({
      corps: {
        utilisateur: { identifiant: 'mjoseph', nom: 'Joseph', prenom: 'Marie', sourceAuth: 'LOCAL' },
        roles: [],
        permissions: [],
      },
    }),
  })
  afficher()
  await userEvent.click(await screen.findByRole('button', { name: 'Notifications (1 non lues)' }))
  await userEvent.click(screen.getByRole('button', { name: /Nouveau rôle : Auditeur interne/ }))
  expect(await screen.findByRole('heading', { name: 'Mon profil' })).toBeInTheDocument()
  expect(appels.map((a) => a.cle)).toContain('POST /api/notifications/3/lue')
  expect(await screen.findByRole('button', { name: 'Notifications' })).toBeInTheDocument()
})

it('change le mot de passe depuis le profil', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session() }),
    'GET /api/notifications': () => ({ corps: { nonLues: 0, dernieres: [] } }),
    'GET /api/profil': () => ({
      corps: {
        utilisateur: { identifiant: 'mjoseph', nom: 'Joseph', prenom: 'Marie', sourceAuth: 'LOCAL' },
        roles: [],
        permissions: [],
      },
    }),
    'POST /api/auth/mot-de-passe': () => ({ corps: session() }),
  })
  afficher('/profil')
  await userEvent.type(await screen.findByLabelText('Nouveau mot de passe'), 'Nouveau-2026')
  // Le mot de passe actuel n'est pas redemandé.
  expect(screen.queryByLabelText('Mot de passe actuel')).not.toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Confirmation'), 'Nouveau-2026')
  await userEvent.click(screen.getByRole('button', { name: 'Changer le mot de passe' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Mot de passe changé.')
  expect(appels.find((a) => a.cle === 'POST /api/auth/mot-de-passe')?.corps).toEqual({
    nouveau: 'Nouveau-2026',
  })
})

it("affiche le journal d'audit et le lien d'export avec les critères", async () => {
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['SOCLE_AUDIT_LIRE', 'SOCLE_AUDIT_EXPORTER']) }),
    'GET /api/notifications': () => ({ corps: { nonLues: 0, dernieres: [] } }),
    'GET /api/journal?page=0': () => ({
      corps: {
        lignes: [
          {
            id: 1,
            horodatage: '2026-12-08T15:00:00Z',
            identifiant: 'inconnu',
            module: 'SOCLE',
            action: 'ECHEC_CONNEXION',
            resume: 'Échec de connexion : Identifiant inconnu',
            resultat: 'ECHEC',
            adresseIp: '10.0.0.5',
          },
        ],
        total: 1,
        page: 0,
        taille: 50,
      },
    }),
    'GET /api/journal?action=ECHEC_CONNEXION&page=0': () => ({ corps: { lignes: [], total: 0, page: 0, taille: 50 } }),
  })
  afficher('/administration/journal')
  expect(await screen.findByText('Échec de connexion : Identifiant inconnu')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Action'), 'ECHEC_CONNEXION')
  expect(screen.getByRole('link', { name: 'Exporter (CSV)' })).toHaveAttribute(
    'href',
    '/api/journal/export?action=ECHEC_CONNEXION',
  )
  expect(await screen.findByText('Aucune ligne ne correspond.')).toBeInTheDocument()
})
