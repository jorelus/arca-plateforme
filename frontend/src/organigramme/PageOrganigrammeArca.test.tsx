import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { EntiteVue } from './PageOrganigrammeArca.tsx'

/** Agent sans aucune permission : la page lui est ouverte (D-56). */
const session = {
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 3, roles: [], permissions: [] },
  dureeInactiviteMax: 1800,
}

const entite = (id: number, libelle: string, type: EntiteVue['type'], parentId: number | null,
  responsable: EntiteVue['responsable'] = null): EntiteVue => ({
  id, code: libelle, libelle, sigle: null, type, parentId, titreResponsable: 'Responsable', responsable,
})

const ENTITES: EntiteVue[] = [
  entite(10, "Conseil d'administration", 'CONSEIL_ADMINISTRATION', null),
  {
    ...entite(1, 'Direction générale', 'DIRECTION_GENERALE', 10,
      { id: 21, prenom: 'Marie', nom: 'Joseph', fonction: null, photoVersion: 1765300000 }),
    titreAdjoint: 'Directeur général adjoint',
    adjoint: { id: 23, prenom: 'Luc', nom: 'Jean', fonction: null, photoVersion: null },
  },
  entite(4, 'Cellule de communication', 'CELLULE', 1),
  entite(2, 'Direction administrative', 'DIRECTION', 1,
    { id: 22, prenom: 'Paul', nom: 'Pierre', fonction: null, photoVersion: null }),
  entite(3, 'Service logistique', 'SERVICE', 2),
]

describe("Organigramme de l'ARCA", () => {
  it('est ouvert à un agent sans permission et dessine le conseil, la DG, les directions et les services', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session }),
      'GET /api/organigramme': () => ({ corps: ENTITES }),
    })
    render(
      <MemoryRouter initialEntries={['/organigramme']}>
        <FournisseurAuth>
          <App />
        </FournisseurAuth>
      </MemoryRouter>,
    )
    expect(await screen.findByRole('heading', { name: "Organigramme de l'ARCA" })).toBeInTheDocument()
    const menu = screen.getByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: "Organigramme de l'ARCA" })).toBeInTheDocument()

    // Le conseil est la racine, la DG en dessous.
    const conseil = screen.getByText("Conseil d'administration").closest('li')!
    expect(within(conseil).getByText('Direction générale')).toBeInTheDocument()
    // Photo quand elle existe, initiales sinon.
    expect(screen.getByRole('img', { name: 'Photo de Marie Joseph' })).toHaveAttribute(
      'src', '/api/utilisateurs/21/photo?v=1765300000')
    expect(screen.getByText('PP')).toBeInTheDocument()
    // Le DGA figure sur la carte de la DG ; une cellule est dessinée sous la DG.
    expect(screen.getByText('Directeur général adjoint')).toBeInTheDocument()
    expect(screen.getByText('Luc Jean')).toBeInTheDocument()
    expect(within(conseil).getByText('Cellule de communication')).toBeInTheDocument()
    // Le service est empilé sous sa direction ; sans responsable, c'est dit.
    const pile = screen.getByRole('list', { name: 'Rattachés à Direction administrative' })
    expect(within(pile).getByText('Service logistique')).toBeInTheDocument()
    expect(within(pile).getByText('Responsable : non désigné')).toBeInTheDocument()
  })
})
