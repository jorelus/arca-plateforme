import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { CandidatInterim, InterimVue } from './interims.ts'

const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

const interim = (plus: Partial<InterimVue>): InterimVue => ({
  demandeId: 31,
  absent: 'Marie Pierre',
  fonction: 'Directrice',
  entites: ['Direction administrative'],
  du: '2027-01-11',
  au: '2027-01-17',
  reprise: '2027-01-18',
  propose: 'Luc Jean',
  etat: null,
  remplacant: null,
  motif: null,
  decidePar: null,
  decideLe: null,
  roles: [
    { attributionId: 5, libelle: 'Directeur', portee: 'Direction administrative', dejaDetenu: false },
    { attributionId: 6, libelle: 'Demandeur', portee: "toute l'ARCA", dejaDetenu: true },
  ],
  acte: null,
  congeDuDg: false,
  peutDesigner: false,
  peutActiver: false,
  peutTerminer: false,
  ...plus,
})

const candidats: CandidatInterim[] = [
  { utilisateurId: 1, nom: 'Anne Absente', detail: 'Direction juridique', memeRang: true, propose: false, empechement: 'en congé du 11/01/2027 au 15/01/2027' },
  { utilisateurId: 2, nom: 'Luc Jean', detail: 'Direction technique', memeRang: true, propose: true, empechement: null },
  { utilisateurId: 3, nom: 'Paul Simple', detail: 'Comptabilité', memeRang: false, propose: false, empechement: null },
]

function afficher() {
  render(
    <MemoryRouter initialEntries={['/rh/interims']}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('Intérims', () => {
  it('montre au DG le remplaçant proposé par le responsable et demande un motif pour un autre rang', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_INTERIM_DESIGNER']) }),
      'GET /api/rh/interims': () => ({ corps: [interim({ peutDesigner: true })] }),
      'GET /api/rh/interims/31/candidats': () => ({ corps: candidats }),
      'POST /api/rh/interims/31/designation': () => ({ corps: interim({ etat: 'DESIGNE' }) }),
    })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Confirmer le remplaçant' }))
    const fenetre = within(await screen.findByRole('dialog', { name: 'Intérim de Marie Pierre' }))
    const champ = await fenetre.findByRole('combobox', { name: /Remplaçant/ })
    expect(champ).toHaveValue('Luc Jean')
    expect(fenetre.getByRole('textbox', { name: /Motif/ })).not.toBeRequired()
    await userEvent.click(champ)
    expect(fenetre.getByRole('option', { name: /Anne Absente/ })).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(fenetre.getByRole('option', { name: /Paul Simple/ }))
    const motif = fenetre.getByRole('textbox', { name: /Motif/ })
    expect(motif).toBeRequired()
    await userEvent.type(motif, 'Connaît les dossiers')
    await userEvent.click(fenetre.getByRole('button', { name: 'Désigner' }))
    await waitFor(() =>
      expect(appels).toContainEqual({
        cle: 'POST /api/rh/interims/31/designation',
        corps: { remplacantId: 3, motif: 'Connaît les dossiers' },
      }),
    )
    expect(await screen.findByText(/Paul Simple assure l'intérim de Marie Pierre/)).toBeInTheDocument()
  })

  it("le DG confie son intérim à une personne extérieure à l'ARCA", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['RH_INTERIM_DESIGNER']) }),
      'GET /api/rh/interims': () => ({ corps: [interim({ peutDesigner: true, congeDuDg: true, propose: null })] }),
      'GET /api/rh/interims/31/candidats': () => ({ corps: candidats }),
      'POST /api/rh/interims/31/exterieur': () => ({ corps: interim({ etat: 'ACTIF' }) }),
    })
    afficher()
    await userEvent.click(await screen.findByRole('button', { name: 'Désigner le remplaçant' }))
    const fenetre = within(await screen.findByRole('dialog', { name: 'Votre intérimaire' }))
    await userEvent.type(fenetre.getByRole('textbox', { name: /Nom et prénom/ }), 'Paul Michel')
    await userEvent.type(fenetre.getByRole('textbox', { name: /Fonction et institution/ }), 'Directeur du Trésor, MEF')
    await userEvent.click(fenetre.getByRole('button', { name: 'Enregistrer' }))
    await waitFor(() =>
      expect(appels).toContainEqual({
        cle: 'POST /api/rh/interims/31/exterieur',
        corps: { nom: 'Paul Michel', fonction: 'Directeur du Trésor, MEF', acte: null },
      }),
    )
  })

  it("l'administrateur ouvre les rôles que le remplaçant n'a pas", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['SOCLE_ROLE_ATTRIBUER']) }),
      'GET /api/rh/interims': () => ({
        corps: [interim({ etat: 'DESIGNE', remplacant: 'Luc Jean', decidePar: 'Le DG', decideLe: '2027-01-05T14:00:00Z', peutActiver: true })],
      }),
      'POST /api/rh/interims/31/activation': () => ({ corps: interim({ etat: 'ACTIF' }) }),
    })
    afficher()
    expect(await screen.findAllByRole('link', { name: 'Intérims' })).toHaveLength(1)
    expect(screen.queryByRole('button', { name: /remplaçant/ })).not.toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: 'Ouvrir les accès' }))
    const fenetre = within(screen.getByRole('dialog'))
    expect(fenetre.getByRole('checkbox', { name: /Demandeur/ })).toBeDisabled()
    await userEvent.click(fenetre.getByRole('button', { name: 'Ouvrir les accès' }))
    await waitFor(() =>
      expect(appels).toContainEqual({ cle: 'POST /api/rh/interims/31/activation', corps: { attributionIds: [5] } }),
    )
  })

  it('le responsable propose son remplaçant dans sa demande de congé', async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session([]) }),
      'GET /api/rh/conges?vue=MES_DEMANDES': () => ({ corps: [] }),
      'GET /api/rh/conges/types': () => ({
        corps: [{ id: 1, code: 'ANNUEL', libelle: 'Congé annuel', decompteSolde: true, joursParExercice: 15, justificatifRequis: false, actif: true, imputeSur: null, plafondJours: null, plafondParExercice: false }],
      }),
      'POST /api/rh/conges/simulation': () => ({
        corps: { joursOuvrables: 5, dateReprise: '2099-01-12', exercice: 2098, libelleExercice: '2098-2099', solde: null, chevauchement: null },
      }),
      'GET /api/rh/conges/remplacants?du=2099-01-05&au=2099-01-09': () => ({
        corps: { responsable: true, dg: false, candidats: candidats.filter((c) => c.memeRang) },
      }),
      'POST /api/rh/conges': () => ({ statut: 422, corps: { code: 'X', message: 'Arrêt du test' } }),
    })
    render(
      <MemoryRouter initialEntries={['/rh/conges?nouvelle=1']}>
        <FournisseurAuth>
          <App />
        </FournisseurAuth>
      </MemoryRouter>,
    )
    const f = within(await screen.findByRole('dialog', { name: 'Nouvelle demande de congé' }))
    fireEvent.change(await f.findByLabelText('Du'), { target: { value: '2099-01-05' } })
    fireEvent.change(f.getByLabelText('Au (inclus)'), { target: { value: '2099-01-09' } })
    await userEvent.click(await f.findByRole('combobox', { name: 'Remplaçant proposé' }))
    expect(f.getByRole('option', { name: /Anne Absente/ })).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(f.getByRole('option', { name: /Luc Jean/ }))
    await userEvent.type(f.getByLabelText(/mot de passe/i, { selector: 'input' }), 'secret')
    await userEvent.click(f.getByRole('button', { name: 'Signer et soumettre' }))
    await waitFor(() =>
      expect(appels).toContainEqual({ cle: 'POST /api/rh/conges', corps: expect.objectContaining({ remplacantId: 2 }) }),
    )
  })
})
