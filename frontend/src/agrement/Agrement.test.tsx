import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { FicheCompagnie } from './types.ts'

/** Session simulée, avec les permissions voulues. */
const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

const AGENT = [
  'AGREMENT_NOM_RECHERCHER', 'AGREMENT_REGISTRE_CONSULTER', 'AGREMENT_REGISTRE_EXPORTER', 'AGREMENT_COMPAGNIE_GERER',
  'AGREMENT_CERTIFICAT_GENERER', 'AGREMENT_CERTIFICAT_REIMPRIMER', 'AGREMENT_CERTIFICAT_ANNULER',
]

/** Affiche l'application à l'adresse donnée. */
function afficher(chemin: string) {
  render(
    <MemoryRouter initialEntries={[chemin]}>
      <FournisseurAuth>
        <App />
      </FournisseurAuth>
    </MemoryRouter>,
  )
}

const types = [{ id: 1, code: 'ASSUREUR', libelle: "Compagnie d'assurance", actif: true, version: 0 }]

/** Fiche d'une compagnie agréée, avec les actions voulues. */
const fiche = (actions: FicheCompagnie['actions']): FicheCompagnie => ({
  compagnie: {
    id: 5, raisonSociale: 'Alliance Assurances S.A.', nomNormalise: 'ALLIANCE ASSURANCES', sigle: 'AA', typeId: 1,
    typeLibelle: "Compagnie d'assurance", identifiantLegal: '000-111', adresse: 'Port-au-Prince', telephone: null,
    courriel: null, representant: null, sysadecId: null, statut: 'AGREEE', ficheControlee: true,
    motifAnnulation: null, directionId: 4, creeLe: '2026-12-09T15:00:00Z', version: 0,
  },
  decisions: [{ id: 1, nature: 'APPROBATION', reference: 'DEC-12', dateDecision: '2026-12-01', observations: null, creeLe: '2026-12-09T15:00:00Z' }],
  approbationEnVigueur: { id: 1, nature: 'APPROBATION', reference: 'DEC-12', dateDecision: '2026-12-01', observations: null, creeLe: '2026-12-09T15:00:00Z' },
  actions,
  complements: { certificats: [] },
})

afterEach(() => vi.unstubAllGlobals())

describe('Module Certificats d\'agrément', () => {
  it("montre à l'agent du guichet la recherche de nom, sans la reprise ni les paramètres", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['AGREMENT_NOM_RECHERCHER', 'AGREMENT_REGISTRE_CONSULTER']) }),
    })
    afficher('/')
    const menu = await screen.findByRole('navigation', { name: 'Menu principal' })
    expect(within(menu).getByRole('link', { name: "Disponibilité d'un nom" })).toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Registre des certificats' })).toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Reprise SYSADEC' })).not.toBeInTheDocument()
    expect(within(menu).queryByRole('link', { name: 'Paramètres' })).not.toBeInTheDocument()
  })

  it('signale un nom à vérifier avec les noms proches', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(['AGREMENT_NOM_RECHERCHER']) }),
      'GET /api/agrement/disponibilite?nom=Aliance%20Assurance': () => ({
        corps: {
          nom: 'Aliance Assurance', nomNormalise: 'ALIANCE ASSURANCE', resultat: 'A_VERIFIER', seuil: 0.5, identiques: [],
          similaires: [{ id: 5, raisonSociale: 'Alliance Assurances S.A.', sigle: null, typeLibelle: "Compagnie d'assurance", statut: 'RETIREE', ressemblance: 0.71 }],
        },
      }),
    })
    afficher('/agrement/disponibilite')
    await userEvent.type(await screen.findByLabelText('Nom recherché'), 'Aliance Assurance')
    await userEvent.click(screen.getByRole('button', { name: 'Vérifier' }))
    expect(await screen.findByRole('status')).toHaveTextContent('À vérifier')
    const ligne = screen.getByRole('row', { name: /Alliance Assurances/ })
    expect(ligne).toHaveTextContent('Agrément retiré')
    expect(ligne).toHaveTextContent('71 %')
    // Sans droit de consultation du registre, pas de lien vers la fiche.
    expect(within(ligne).queryByRole('link')).not.toBeInTheDocument()
  })

  it('affiche les fiches en doublon quand le serveur refuse un nom déjà pris (RG-08)', async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(AGENT) }),
      'GET /api/agrement/types': () => ({ corps: types }),
      'GET /api/agrement/compagnies?page=0&taille=25': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
      'POST /api/agrement/compagnies': () => ({
        statut: 409,
        corps: {
          detail: 'Une compagnie porte déjà ce nom (« Alliance Assurances S.A. »).', code: 'DOUBLON',
          doublons: [{ id: 5, raisonSociale: 'Alliance Assurances S.A.', typeLibelle: "Compagnie d'assurance", statut: 'AGREEE', motif: 'MEME_NOM' }],
        },
      }),
    })
    afficher('/agrement/compagnies')
    await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer une compagnie agréée' }))
    const dialogue = screen.getByRole('dialog')
    await userEvent.type(within(dialogue).getByLabelText('Raison sociale'), 'ALLIANCE ASSURANCES')
    await userEvent.selectOptions(await within(dialogue).findByLabelText('Type de compagnie'), '1')
    await userEvent.type(within(dialogue).getByLabelText('Référence'), 'DEC-13')
    await userEvent.type(within(dialogue).getByLabelText('Date de la décision'), '2026-12-02')
    await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer' }))
    expect(await within(dialogue).findByRole('alert')).toHaveTextContent('déjà ce nom')
    expect(within(dialogue).getByRole('link', { name: 'Alliance Assurances S.A.' })).toHaveAttribute('href', '/agrement/compagnies/5')
  })

  it('génère le certificat et ouvre le PDF dans un nouvel onglet', async () => {
    const onglet = { location: { href: '' }, close: vi.fn() }
    vi.stubGlobal('open', vi.fn(() => onglet))
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:certificat'), revokeObjectURL: vi.fn() }))
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(AGENT) }),
      'GET /api/agrement/compagnies/5': () => ({ corps: fiche(['MODIFIER', 'DECISION', 'ANNULER_FICHE', 'GENERER_CERTIFICAT']) }),
      'POST /api/agrement/certificats': () => ({ statut: 201, corps: {} }),
    })
    afficher('/agrement/compagnies/5')
    await userEvent.click(await screen.findByRole('button', { name: 'Générer le certificat' }))
    expect(await screen.findByRole('status')).toHaveTextContent('généré')
    expect(appels.find((a) => a.cle === 'POST /api/agrement/certificats')?.corps).toEqual({ compagnieId: 5 })
    expect(onglet.location.href).toBe('blob:certificat')
  })

  it("ne propose pour une compagnie agréée que la suspension ou le retrait", async () => {
    serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(AGENT) }),
      'GET /api/agrement/compagnies/5': () => ({ corps: fiche(['MODIFIER', 'DECISION', 'ANNULER_FICHE']) }),
    })
    afficher('/agrement/compagnies/5')
    await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer une décision' }))
    const options = within(screen.getByLabelText('Décision')).getAllByRole('option').map((o) => o.textContent)
    expect(options).toEqual(['Suspension', "Retrait de l'agrément"])
  })

  it("envoie la liste des noms au site web et signale l'adresse non réglée", async () => {
    const appels = serveurFactice({
      'GET /api/auth/session': () => ({ corps: session(AGENT) }),
      'GET /api/agrement/site-web/publications': () => ({
        corps: { destination: 'Aucune (adresse du site non réglée)', configuree: false, nombreActuel: 12, publications: [] },
      }),
      'POST /api/agrement/site-web/publications': () => ({
        corps: { id: 1, debut: '2026-12-10T08:00:00Z', fin: '2026-12-10T08:00:01Z', statut: 'NON_CONFIGUREE',
          destination: 'Aucune', nombre: 12, empreinteSha256: 'a'.repeat(64), message: null, lancePar: 7 },
      }),
    })
    afficher('/agrement/site-web')
    expect(await screen.findByText(/adresse du site n'est pas encore réglée/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Envoyer maintenant' }))
    expect(await screen.findByRole('status')).toHaveTextContent('12 nom(s)')
    expect(appels.some((a) => a.cle === 'POST /api/agrement/site-web/publications')).toBe(true)
  })
})
