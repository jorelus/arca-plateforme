import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from '../App.tsx'
import { FournisseurAuth } from '../auth/ContexteAuth.tsx'
import { DialogueDocument, DialogueRemplacement } from './DialoguesVehicule.tsx'
import { TableauCouts } from './Couts.tsx'
import { aujourdhuiIso } from '../composants/outils.ts'
import { serveurFactice } from '../test/serveurFactice.ts'
import type { Controle } from './controles.ts'
import type { Bon, FicheDemande, FicheVehicule, LigneDemande } from './types.ts'

/** Session simulée, avec les permissions voulues. */
const session = (permissions: string[]) => ({
  connecte: true,
  etape: null,
  utilisateur: { id: 7, identifiant: 'agent', nomComplet: 'Agent ARCA', directionId: 4, roles: [], permissions },
  dureeInactiviteMax: 1800,
})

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

const acces = (gerer: boolean, consulter: boolean) => ({
  'GET /api/vehicules/acces': () => ({ corps: { gerer, consulter, demander: false, valider: false } }),
})

/** Demande d'essai, telle que dans la liste. */
const ligne: LigneDemande = {
  id: 5,
  destination: 'Les Cayes',
  direction: 'Direction des agréments',
  demandeur: 'Marie Pierre',
  depart: '2027-01-11T12:00:00Z',
  retour: '2027-01-12T21:00:00Z',
  passagers: 3,
  statut: 'VALIDEE',
  vehicule: null,
  conducteur: null,
}
/** Fiche complète de la demande d'essai. */
const demande: FicheDemande = {
  demande: ligne,
  directionId: 4,
  motif: 'Visite de contrôle',
  avecChauffeur: true,
  soumiseLe: '2026-12-22T12:00:00Z',
  vehiculeId: null,
  conducteurId: null,
  kilometrageDepart: null,
  kilometrageRetour: null,
  retourEffectif: null,
  probleme: null,
  kilometrageVehicule: null,
  etapes: [{ nature: 'SOUMISSION', auteur: 'Marie Pierre', date: '2026-12-22T12:00:00Z', commentaire: null }],
  actions: { modifier: false, annuler: false, valider: false, refuser: false, attribuer: true, retour: false },
  version: 2,
}

test('un chef de service demande un véhicule et arrive sur sa demande', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_DEMANDE_CREER']) }),
    'GET /api/vehicules/demandes?vue=MIENNES&page=0&taille=25': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
    'POST /api/vehicules/demandes': () => ({ statut: 201, corps: demande }),
    'GET /api/vehicules/demandes/5': () => ({ corps: { ...demande, actions: { ...demande.actions, attribuer: false } } }),
  })
  afficher('/vehicules/demandes?nouvelle=1')
  const dialogue = await screen.findByRole('dialog')
  await userEvent.type(within(dialogue).getByLabelText(/Destination/), 'Les Cayes')
  await userEvent.type(within(dialogue).getByLabelText(/Motif/), 'Visite de contrôle')
  await userEvent.type(within(dialogue).getByLabelText(/Départ/), '2027-01-11T07:00')
  await userEvent.type(within(dialogue).getByLabelText(/Retour prévu/), '2027-01-12T16:00')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Envoyer la demande' }))

  expect(await screen.findByRole('heading', { name: 'Les Cayes' })).toBeInTheDocument()
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/demandes')?.corps).toMatchObject({
    destination: 'Les Cayes',
    motif: 'Visite de contrôle',
    depart: '2027-01-11T07:00',
    retour: '2027-01-12T16:00',
    passagers: 1,
    avecChauffeur: true,
  })
  expect(screen.queryByRole('link', { name: 'Parc de véhicules' })).not.toBeInTheDocument()
})

test("le gestionnaire du parc demande un véhicule au nom d'un service", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    'GET /api/vehicules/acces': () => ({ corps: { gerer: true, consulter: true, demander: true, valider: false } }),
    'GET /api/vehicules/demandes?vue=A_ATTRIBUER&page=0&taille=25': () => ({ corps: { elements: [], total: 0, page: 0, pages: 0 } }),
    'GET /api/organigramme': () => ({ corps: [{ id: 8, code: 'DIR-08', libelle: 'Agréments', type: 'DIRECTION', parentId: null }] }),
    'POST /api/vehicules/demandes': () => ({ statut: 201, corps: demande }),
    'GET /api/vehicules/demandes/5': () => ({ corps: demande }),
  })
  afficher('/vehicules/demandes')
  await userEvent.click(await screen.findByRole('button', { name: 'Demander un véhicule' }))
  const dialogue = await screen.findByRole('dialog')
  await within(dialogue).findByRole('option', { name: 'Agréments' })
  await userEvent.selectOptions(within(dialogue).getByLabelText(/Pour quelle direction/), '8')
  await userEvent.type(within(dialogue).getByLabelText(/Destination/), 'Les Cayes')
  await userEvent.type(within(dialogue).getByLabelText(/Motif/), 'Visite')
  await userEvent.type(within(dialogue).getByLabelText(/Départ/), '2027-01-11T07:00')
  await userEvent.type(within(dialogue).getByLabelText(/Retour prévu/), '2027-01-12T16:00')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Envoyer la demande' }))
  expect(await screen.findByRole('heading', { name: 'Les Cayes' })).toBeInTheDocument()
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/demandes')?.corps).toMatchObject({ directionId: 8, destination: 'Les Cayes' })
})

test("seul le directeur dont relève la logistique voit le parc dans le menu", async () => {
  const routes = {
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_DEMANDE_CREER', 'VEHICULES_DEMANDE_VALIDER']) }),
    'GET /api/vehicules/mes-vehicules': () => ({ corps: { missions: [], vehicules: [] } }),
  }
  serveurFactice({ ...routes, ...acces(false, true) })
  afficher('/vehicules/mes-missions')
  expect(await screen.findByRole('link', { name: 'Parc de véhicules' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Bons et carburant' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Paramètres des véhicules' })).not.toBeInTheDocument()
})

test('le gestionnaire attribue un véhicule libre et un chauffeur', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER', 'VEHICULES_CONSULTER']) }),
    ...acces(true, true),
    'GET /api/vehicules/demandes/5': () => ({ corps: demande }),
    'GET /api/vehicules/demandes/5/vehicules': () => ({
      corps: [
        { id: 1, libelle: 'AA-1 Toyota Hilux', places: 5, empechement: null, avertissement: 'Assurance proche' },
        { id: 2, libelle: 'AA-2 Nissan Patrol', places: 5, empechement: 'Au garage', avertissement: null },
      ],
    }),
    'GET /api/vehicules/agents?q=': () => ({ corps: [] }),
    'GET /api/vehicules/agents?q=jean': () => ({
      corps: [{ id: 30, matricule: 'M-030', nomComplet: 'Jean Louis', direction: 'Logistique' }],
    }),
    'POST /api/vehicules/demandes/5/attribution': () => ({ corps: demande }),
  })
  afficher('/vehicules/demandes/5')
  await userEvent.click(await screen.findByRole('button', { name: 'Attribuer un véhicule' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.click(await within(dialogue).findByRole('radio', { name: /Toyota Hilux/ }))
  expect(within(dialogue).queryByRole('radio', { name: /Nissan/ })).not.toBeInTheDocument()
  expect(within(dialogue).getByText(/Au garage/)).toBeInTheDocument()
  await userEvent.type(within(dialogue).getByRole('combobox', { name: /Chauffeur/ }), 'jean')
  await userEvent.click(await within(dialogue).findByRole('option', { name: /Jean Louis/ }))
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Attribuer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/demandes/5/attribution')?.corps).toEqual({
    vehiculeId: 1,
    conducteurId: 30,
  })
})

test('les totaux des bons de génératrice laissent de côté les bons annulés', async () => {
  const bon: Bon = {
    id: 1,
    numero: 'BC-2026-0001',
    bienId: 9,
    vehiculeId: null,
    kilometrage: null,
    coupures: {},
    directionId: null,
    direction: null,
    beneficiaire: 'ARCA-GEN-2026-0001 · Caterpillar',
    date: '2026-12-10',
    carburant: 'DIESEL',
    gallons: 40,
    montant: 30000,
    station: null,
    retirePar: null,
    observations: null,
    annule: false,
    motifAnnulation: null,
    version: 0,
  }
  const bonVehicule = { ...bon, id: 3, numero: 'BC-2026-0003', bienId: null, vehiculeId: 1, gallons: 7, coupures: { '500': 1 }, montant: 500 }
  const bons = [bonVehicule, bon, { ...bon, id: 2, numero: 'BC-2026-0002', gallons: 15, montant: 9000, annule: true, motifAnnulation: 'Doublon' }]
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER', 'VEHICULES_CONSULTER']) }),
    ...acces(true, true),
    'GET /api/vehicules/generatrices': () => ({
      corps: [{ id: 9, numeroInventaire: 'ARCA-GEN-2026-0001', libelle: 'Caterpillar', reformee: false }],
    }),
    'POST /api/vehicules/bons': () => ({ statut: 201, corps: bon }),
  })
  // La période par défaut dépend de la date du jour.
  const vrai = globalThis.fetch
  vi.stubGlobal('fetch', (url: string, init?: RequestInit) =>
    url.startsWith('/api/vehicules/bons?') ? Promise.resolve(Response.json(bons)) : vrai(url, init),
  )
  afficher('/vehicules/carburant?onglet=bons')
  const total = (await screen.findByText(/Total, hors bons annulés/)).closest('tr')!
  expect(total).toHaveTextContent('40')
  expect(total).not.toHaveTextContent('55')
  expect(screen.queryByText('BC-2026-0003')).not.toBeInTheDocument()

  await userEvent.click(await screen.findByRole('button', { name: 'Nouveau bon' }))
  const dialogue = screen.getByRole('dialog')
  expect(within(dialogue).getByLabelText(/Gallons/)).toBeRequired()
  expect(within(dialogue).getByLabelText(/Montant/)).toBeRequired()
  await userEvent.type(within(dialogue).getByLabelText(/Gallons/), '12.5')
  await userEvent.type(within(dialogue).getByLabelText(/Montant/), '9375')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons')?.corps).toMatchObject({ bienId: 9, gallons: 12.5, montant: 9375 })
})

test('le chauffeur enregistre le kilométrage au retour de sa mission', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/mes-vehicules': () => ({
      corps: {
        missions: [{ demande: { ...ligne, statut: 'ATTRIBUEE', vehicule: 'AA-1 Toyota Hilux' }, retour: true, kilometrage: 42000 }],
        vehicules: [],
      },
    }),
    'POST /api/vehicules/demandes/5/retour': () => ({ corps: demande }),
  })
  afficher('/vehicules/mes-missions')
  await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer le retour' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.type(within(dialogue).getByLabelText(/Kilométrage au retour/), '42310')
  await toutEstBon(dialogue)
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer le retour' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/demandes/5/retour')?.corps).toMatchObject({
    kilometrage: 42310,
    probleme: null,
    controle: { jauge: 2, points: expect.arrayContaining([{ point: 'PNEUS', etat: 'BON', remarque: null }]) },
  })
})

/** Répond « Bon » à chaque point et la moitié à la jauge. */
async function toutEstBon(dialogue: HTMLElement) {
  await userEvent.click(within(dialogue).getByRole('radio', { name: '1/2' }))
  for (const r of within(dialogue).getAllByRole('radio', { name: 'Bon' })) await userEvent.click(r)
}

/** Contrôle d'essai avec un problème de carrosserie. */
const controle = (moment: 'DEPART' | 'RETOUR', nouveau: boolean): Controle => ({
  id: moment === 'DEPART' ? 1 : 2,
  demandeId: 5,
  destination: 'Les Cayes',
  vehiculeId: 3,
  moment,
  faitLe: '2027-01-11T11:00:00Z',
  auteur: 'Paul Jean',
  jauge: 4,
  apresDepart: false,
  photosOuvertes: false,
  points: [{ point: 'CARROSSERIE', etat: 'A_SIGNALER', remarque: 'Portière rayée', nouveau }],
  photos: [],
})

test('le chauffeur contrôle le véhicule avant de partir et décrit ce qui ne va pas', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/mes-vehicules': () => ({
      corps: {
        missions: [{ demande: { ...ligne, statut: 'ATTRIBUEE', vehicule: 'AA-1 Toyota Hilux' }, controler: true, retour: false, kilometrage: 42000 }],
        vehicules: [],
      },
    }),
    'POST /api/vehicules/demandes/5/controle-depart': () => ({ statut: 201, corps: [controle('DEPART', false)] }),
  })
  afficher('/vehicules/mes-missions')
  await userEvent.click(await screen.findByRole('button', { name: 'Contrôler avant le départ' }))
  const dialogue = screen.getByRole('dialog')
  await toutEstBon(dialogue)
  await userEvent.click(within(within(dialogue).getByRole('group', { name: /Pneus/ })).getByRole('radio', { name: 'À signaler' }))
  const remarque = within(dialogue).getByLabelText(/Pneus : ce qui ne va pas/)
  expect(remarque).toBeRequired()
  await userEvent.type(remarque, 'Pneu avant lisse')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer le contrôle' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  const corps = appels.find((a) => a.cle === 'POST /api/vehicules/demandes/5/controle-depart')?.corps as { points: unknown[] }
  expect(corps.points).toHaveLength(10)
  expect(corps.points).toContainEqual({ point: 'PNEUS', etat: 'A_SIGNALER', remarque: 'Pneu avant lisse' })
})

test('la fiche de la mission montre ce qui était bon au départ', async () => {
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/demandes/5': () => ({
      corps: { ...demande, vehiculeId: 3, demande: { ...ligne, statut: 'CLOTUREE' }, actions: { ...demande.actions, attribuer: false } },
    }),
    'GET /api/vehicules/demandes/5/controles': () => ({ corps: [{ ...controle('DEPART', false), points: [] }, controle('RETOUR', true)] }),
  })
  afficher('/vehicules/demandes/5')
  expect(await screen.findByText('Bon au départ')).toBeInTheDocument()
  expect(screen.queryByText(/la comparaison est impossible/)).not.toBeInTheDocument()
  expect(screen.getByText('Tout est bon')).toBeInTheDocument()
})

test("la logistique enregistre un plein payé à la station avec sa facture", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/parc': () => ({ corps: [{ id: 3, immatriculation: 'SE-01', libelle: 'Toyota Hilux', statut: 'EN_SERVICE' }] }),
    'GET /api/vehicules/parc/3': () => ({ corps: { id: 3, carburant: 'DIESEL', kilometrage: 42000 } }),
    [`GET /api/vehicules/bons?du=${aujourdhuiIso().slice(0, 7)}-01&au=${aujourdhuiIso()}`]: () => ({ corps: [] }),
    'POST /api/vehicules/bons': () => ({ statut: 201, corps: { id: 12 } }),
    'POST /api/vehicules/factures/PLEIN/12': () => ({ statut: 201, corps: { id: 1 } }),
  })
  afficher('/vehicules/carburant?onglet=vehicules')
  await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer un plein payé' }))
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/^Véhicule/), '3')
  expect(await dialogue.findByText(/Dernier relevé/)).toBeInTheDocument()
  await userEvent.type(dialogue.getByLabelText(/^Gallons/), '12.5')
  await userEvent.type(dialogue.getByLabelText(/^Montant/), '8437.5')
  await userEvent.type(dialogue.getByLabelText(/^Kilométrage/), '42100')
  await userEvent.upload(dialogue.getByLabelText(/^Facture/), new File(['x'], 'facture.png', { type: 'image/png' }))
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons')?.corps).toMatchObject({
    achatDirect: true, vehiculeId: 3, carburant: 'DIESEL', gallons: 12.5, montant: 8437.5, kilometrage: 42100,
  })
  expect(appels.some((a) => a.cle === 'POST /api/vehicules/factures/PLEIN/12')).toBe(true)
})

test('la logistique sort du carburant de la réserve pour une génératrice', async () => {
  const periode = `?du=${aujourdhuiIso().slice(0, 7)}-01&au=${aujourdhuiIso()}`
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    [`GET /api/vehicules/reserve${periode}`]: () => ({
      corps: {
        restes: [{ carburant: 'DIESEL', gallons: 140, montant: 98000 }, { carburant: 'GAZOLINE', gallons: 0, montant: 0 }],
        mouvements: [
          { id: 1, type: 'ACHAT', date: aujourdhuiIso(), carburant: 'DIESEL', gallons: 140, montant: 98000, mesure: null, fournisseur: 'Total', facture: 'F-7', observations: null, version: 0 },
        ],
      },
    }),
    [`GET /api/vehicules/bons${periode}`]: () => ({ corps: [] }),
    'GET /api/vehicules/parc': () => ({ corps: [] }),
    'GET /api/vehicules/generatrices': () => ({ corps: [{ id: 9, numeroInventaire: 'ARCA-GEN-1', libelle: 'Génératrice', reformee: false }] }),
    'POST /api/vehicules/bons': () => ({ statut: 201, corps: { id: 12 } }),
  })
  afficher('/vehicules/carburant?onglet=reserve')
  expect(await screen.findByText('Facture F-7')).toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Sortir du carburant' }))
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/^Pour/), 'g9')
  expect(dialogue.queryByLabelText(/^Kilométrage/)).not.toBeInTheDocument()
  await userEvent.type(dialogue.getByLabelText(/^Gallons/), '20')
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons')?.corps).toMatchObject({
    deReserve: true, bienId: 9, vehiculeId: null, carburant: 'DIESEL', gallons: 20,
  })
})

test('un contrôle de la réserve prévient quand la perte sur 30 jours dépasse ce qui est accepté', async () => {
  const periode = `?du=${aujourdhuiIso().slice(0, 7)}-01&au=${aujourdhuiIso()}`
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    [`GET /api/vehicules/reserve${periode}`]: () => ({
      corps: { restes: [{ carburant: 'DIESEL', gallons: 100, montant: 70000, ecarts: -4, accepte: 7 }], mouvements: [] },
    }),
    [`GET /api/vehicules/bons${periode}`]: () => ({ corps: [] }),
    'GET /api/vehicules/parc': () => ({ corps: [] }),
    'GET /api/vehicules/generatrices': () => ({ corps: [] }),
  })
  afficher('/vehicules/carburant?onglet=reserve')
  await userEvent.click(await screen.findByRole('button', { name: 'Contrôler la réserve' }))
  const dialogue = within(screen.getByRole('dialog'))
  const mesure = dialogue.getByLabelText(/^Gallons mesurés/)
  await userEvent.type(mesure, '97')
  expect(dialogue.getByRole('status')).toHaveTextContent("C'est dans l'écart accepté")
  expect(dialogue.queryByRole('alert')).not.toBeInTheDocument()
  // Déjà 4 gallons perdus ce mois : 5 de plus font 9, au-dessus de 7.
  await userEvent.clear(mesure)
  await userEvent.type(mesure, '95')
  expect(dialogue.getByRole('alert')).toHaveTextContent('Écart anormal')
})

test("un véhicule reçu sans plaque s'enregistre avec son châssis et sa réception", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/parc': () => ({ corps: [] }),
    'GET /api/vehicules/agents?q=': () => ({ corps: [{ id: 30, matricule: 'M-030', nomComplet: 'Paul Pierre', direction: 'Logistique' }] }),
    'GET /api/vehicules/agents?q=Paul': () => ({ corps: [{ id: 30, matricule: 'M-030', nomComplet: 'Paul Pierre', direction: 'Logistique' }] }),
    'POST /api/vehicules/parc': () => ({ statut: 201, corps: { id: 3 } }),
  })
  afficher('/vehicules/parc')
  await userEvent.click(await screen.findByRole('button', { name: 'Nouveau véhicule' }))
  const d = within(screen.getByRole('dialog'))
  await userEvent.click(d.getByLabelText("La plaque n'est pas encore reçue"))
  expect(d.queryByLabelText(/^Plaque d'immatriculation/)).not.toBeInTheDocument()
  await userEvent.type(d.getByLabelText(/^Numéro de châssis/), 'JTEBU5JR8')
  await userEvent.selectOptions(d.getByLabelText(/^Type/), 'PICK_UP')
  await userEvent.type(d.getByLabelText(/^Marque/), 'Toyota')
  await userEvent.type(d.getByLabelText(/^Modèle/), 'Hilux')
  await userEvent.selectOptions(d.getByLabelText(/^Carburant/), 'DIESEL')
  await userEvent.selectOptions(d.getByLabelText(/^Arrivé par/), 'DON')
  expect(d.getByLabelText(/^Donateur/)).toBeInTheDocument()
  await userEvent.type(d.getByLabelText(/^Kilométrage à la réception/), '12')
  await userEvent.selectOptions(d.getByLabelText(/^État à la réception/), 'NEUF')
  await userEvent.type(d.getByRole('combobox', { name: /^Reçu par/ }), 'Paul')
  await userEvent.click(await d.findByRole('option', { name: /Paul Pierre/ }))
  await userEvent.click(d.getByRole('button', { name: 'Enregistrer' }))
  await waitFor(() => expect(appels.some((a) => a.cle === 'POST /api/vehicules/parc')).toBe(true))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/parc')?.corps).toMatchObject({
    immatriculation: null, plaqueEnAttente: true, numeroChassis: 'JTEBU5JR8', modeAcquisition: 'DON', kilometrage: 12, etatReception: 'NEUF',
    dateReception: aujourdhuiIso(), recuParId: 30,
  })
})

test('le total des bons remis pour un véhicule se calcule par valeur', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER', 'VEHICULES_CONSULTER']) }),
    ...acces(true, true),
    'GET /api/vehicules/parc': () => ({ corps: [{ id: 1, immatriculation: 'AA-1', libelle: 'Toyota Hilux', statut: 'EN_SERVICE' }] }),
    'GET /api/vehicules/parc/1': () => ({ corps: { id: 1, carburant: 'DIESEL', kilometrage: 42000 } }),
    'POST /api/vehicules/bons': () => ({ statut: 201 }),
  })
  afficher('/vehicules/carburant?onglet=vehicules')
  await userEvent.click(await screen.findByRole('button', { name: 'Remettre des bons' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.selectOptions(within(dialogue).getByLabelText(/Véhicule/), '1')
  await within(dialogue).findByText(/42.000.km/)
  const bons = within(within(dialogue).getByRole('group', { name: /Bons remis/ }))
  await userEvent.type(bons.getByLabelText(/^5.000.HTG$/), '3')
  await userEvent.type(bons.getByLabelText(/^250.HTG$/), '2')
  expect(bons.getByText(/15.500.HTG/)).toBeInTheDocument()
  expect(within(dialogue).getByLabelText(/Gallons/)).not.toBeRequired()
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons')?.corps).toMatchObject({
    vehiculeId: 1,
    carburant: 'DIESEL',
    coupures: { 250: 2, 500: 0, 5000: 3 },
    gallons: null,
  })
})

test('le secrétariat donne au chauffeur des bons de son entité, dans la limite de ce qui reste', async () => {
  const bon = { id: 9, numero: 'BC-2026-0009', vehiculeId: 1, bienId: null, beneficiaire: 'AA-1 Toyota Hilux', directionId: 4, montant: 1000, coupures: { 500: 2 }, retirePar: 'Jean Louis', retireParId: 7, aSigner: true, version: 0 }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_BONS_ENTITE']) }),
    'GET /api/vehicules/mes-bons': () => ({
      corps: {
        entites: [{ id: 4, libelle: 'Direction des agréments', solde: { 500: 3, 1000: 1 } }],
        vehicules: [{ id: 1, libelle: 'AA-1 Toyota Hilux', carburant: 'DIESEL', kilometrage: 42000, entites: [4] }],
        recus: [],
        donnes: [],
        personnels: [],
      },
    }),
    'GET /api/vehicules/agents?q=': () => ({ corps: [{ id: 7, matricule: 'A-7', nomComplet: 'Jean Louis', direction: 'Logistique' }] }),
    'POST /api/vehicules/bons': () => ({ statut: 201, corps: bon }),
    'POST /api/vehicules/bons/9/signature/compte': (corps) =>
      (corps as { code: string | null }).code ? { statut: 201, corps: {} } : { statut: 422, corps: { code: 'CODE_REQUIS', detail: 'Saisissez aussi le code.' } },
  })
  afficher('/vehicules/mes-bons')
  expect(await screen.findByText(/2.500.HTG/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Donner des bons au chauffeur' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.click(within(dialogue).getByLabelText(/Chauffeur/))
  await userEvent.click(await within(dialogue).findByRole('option', { name: /Jean Louis/ }))
  const champ = within(dialogue).getByLabelText(/^500.HTG/)
  expect(champ).toHaveAttribute('max', '3')
  await userEvent.type(champ, '2')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons')?.corps).toMatchObject({
    vehiculeId: 1,
    directionId: 4,
    carburant: 'DIESEL',
    retireParId: 7,
    retirePar: null,
    coupures: { 500: 2, 1000: 0 },
  })
  // Le chauffeur signe tout de suite, ici avec son propre compte ; le code se demande si son compte l'exige.
  const signature = await screen.findByRole('dialog', { name: /Signer la réception/ })
  expect(within(signature).getByLabelText(/Personne qui reçoit/)).toHaveValue('Jean Louis')
  await userEvent.click(within(signature).getByLabelText('Avec son compte SIGA'))
  await userEvent.type(within(signature).getByLabelText(/Identifiant/), 'jlouis')
  const secret = within(signature).getByLabelText(/Son mot de passe/)
  expect(secret).toHaveAttribute('type', 'password')
  await userEvent.type(secret, 'Secret-2026')
  await userEvent.click(within(signature).getByRole('button', { name: 'Confirmer la réception' }))
  await userEvent.type(await within(signature).findByLabelText(/Code à 6 chiffres/), '123456')
  await userEvent.click(within(signature).getByRole('button', { name: 'Confirmer la réception' }))
  expect(appels.filter((a) => a.cle.endsWith('/signature/compte')).at(-1)?.corps).toMatchObject({ identifiant: 'jlouis', code: '123456', version: 0 })
})

test('le chauffeur voit ses bons à confirmer et les confirme depuis son compte', async () => {
  const bon = { id: 9, numero: 'BC-2026-0009', vehiculeId: 1, bienId: null, beneficiaire: 'AA-1 Toyota Hilux', directionId: 4, date: '2026-12-28', montant: 1000, coupures: { 500: 2 }, retirePar: 'Jean Louis', retireParId: 7, aSigner: true, peutConfirmer: true, version: 3 }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/mes-bons': () => ({ corps: { entites: [], vehicules: [], recus: [], donnes: [], personnels: [], aConfirmer: [bon] } }),
    'POST /api/vehicules/bons/9/confirmation': () => ({ statut: 201, corps: {} }),
  })
  afficher('/vehicules/mes-bons')
  expect(await screen.findByText('À signer')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Faire signer' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Confirmer la réception' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.type(within(dialogue).getByLabelText(/votre mot de passe/), 'Secret-2026')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Confirmer la réception' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons/9/confirmation')?.corps).toEqual({ signature: 'Secret-2026', version: 3 })
})

test('au retour du chauffeur, les gallons et le kilométrage sont demandés', async () => {
  const bon = { id: 9, numero: 'BC-2026-0009', vehiculeId: 1, bienId: null, beneficiaire: 'AA-1 · Toyota Hilux', directionId: null, direction: null, date: '2026-12-01', carburant: 'DIESEL', montant: 2000, coupures: { 1000: 2 }, gallons: null, kilometrage: null, station: null, retirePar: 'Jean', annule: false, version: 0 }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_BONS_ENTITE']) }),
    'GET /api/vehicules/mes-bons': () => ({ corps: { entites: [], vehicules: [{ id: 1, libelle: 'AA-1', carburant: 'DIESEL', kilometrage: 1, entites: [] }], recus: [], donnes: [bon], personnels: [] } }),
    'POST /api/vehicules/bons/9/retour': () => ({ corps: bon }),
  })
  afficher('/vehicules/mes-bons')
  expect(await screen.findByText('Retour à saisir')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Saisir le retour' }))
  const dialogue = screen.getByRole('dialog')
  expect(within(dialogue).getByLabelText(/Gallons/)).toBeRequired()
  await userEvent.type(within(dialogue).getByLabelText(/Gallons/), '3.5')
  await userEvent.type(within(dialogue).getByLabelText(/Kilométrage/), '10200')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Enregistrer le retour' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons/9/retour')?.corps).toMatchObject({ gallons: 3.5, kilometrage: 10200, version: 0 })
})

test('le rapport donne gallons et montant, et signale les bons sans gallons', async () => {
  // Consommation d'essai.
  const conso = (gallons: number, montant: number, sansGallons = 0) => ({ bons: 3, gallons, montant, sansGallons })
  const cout = { carburant: 9000, entretien: 1500, pieces: 0, assurance: 0, papiers: 0, accidents: 0, total: 10500, rembourse: 0 }
  const rapport = {
    du: '2026-12-01',
    au: '2026-12-23',
    vehicules: conso(12, 9000, 2),
    generatrices: conso(40, 27000),
    total: conso(52, 36000, 2),
    parVehicule: [{ id: 1, libelle: 'AA-1 · Toyota Hilux', affectation: null, missions: 2, kilometres: 300, carburant: conso(12, 9000, 2), entretien: 1500, kmParGallon: null, consommation: { habituelle: 20, recente: 12, ecart: -40, anormale: true } }],
    parEntite: [{ directionId: 4, libelle: 'Agréments', bonsRecus: 5, montantRecu: 5000, donnes: conso(3, 3000), reste: 2000 }],
    personnes: [],
    parGeneratrice: [],
    papiers: [{ vehiculeId: 1, vehicule: 'AA-1 · Toyota Hilux', assurance: { expiration: '2026-12-10', etat: 'DEPASSEE' }, vignette: { expiration: '2027-01-05', etat: 'PROCHE' }, plaque: null, vitresTeintees: null }],
    parMois: [],
    services: [{ vehiculeId: 1, vehicule: 'AA-1 · Toyota Hilux', besoin: 'Prochain entretien', date: null, kilometrage: 10000, kilometrageActuel: 10200, etat: 'DEPASSE' }],
    pieces: [{ date: '2026-12-10', vehiculeId: 1, vehicule: 'AA-1 · Toyota Hilux', piece: 'Filtre (à huile)', quantite: 1, kilometrage: null, reference: null, fournisseur: null, duStock: true, cout: null }],
    parDirection: [{ directionId: 4, libelle: 'Agréments', vehicules: 1, missions: 2, carburant: conso(12, 9000, 2), cout }],
  }
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_CONSULTER']) }),
    ...acces(false, true),
    'GET /api/organigramme': () => ({ corps: [{ id: 4, code: 'DIR-04', libelle: 'Agréments', type: 'DIRECTION', parentId: null }] }),
    'GET /api/vehicules/parc': () => ({ corps: [] }),
    'GET /api/vehicules/rapport/chauffeurs': () => ({ corps: [{ id: 8, nom: 'Jean Testeur' }] }),
    'GET /api/vehicules/rapport?du=2026-12-01&au=2026-12-23': () => ({ corps: rapport }),
    'GET /api/vehicules/rapport?du=2026-12-01&au=2026-12-23&direction=4': () => ({
      corps: { ...rapport, filtres: [{ nom: 'Direction ou service', valeur: 'Agréments' }] },
    }),
    'GET /api/vehicules/rapport?du=2026-12-01&au=2026-12-23&direction=4&chauffeur=8': () => ({
      corps: { ...rapport, filtres: [{ nom: 'Chauffeur', valeur: 'Jean Testeur' }] },
    }),
  })
  afficher('/vehicules/rapport?du=2026-12-01&au=2026-12-23')
  expect(await screen.findByText(/52.gal/)).toBeInTheDocument()
  expect(screen.getByText(/2 bons n'ont pas encore/)).toBeInTheDocument()
  expect(screen.getByText('Dépassé')).toBeInTheDocument()
  expect(screen.getByText('Filtre (à huile)')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Consommation anormale' })).toBeInTheDocument()
  expect(screen.getByText('-40 %')).toBeInTheDocument()
  const papiers = within(screen.getByRole('heading', { name: 'Papiers des véhicules' }).nextElementSibling as HTMLElement)
  expect(papiers.getByText('Expirée')).toBeInTheDocument()
  expect(papiers.getByText('Proche')).toBeInTheDocument()
  expect(papiers.getAllByText('Non enregistrée')).toHaveLength(1)
  expect(screen.getByRole('link', { name: 'Télécharger en Excel' })).toHaveAttribute('href', '/api/vehicules/rapport/excel?du=2026-12-01&au=2026-12-23')
  await userEvent.click(screen.getByRole('link', { name: 'Agréments' }))
  expect(await screen.findByText('Direction ou service : Agréments')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Chauffeur'), 'Jean Testeur')
  expect(await screen.findByText('Chauffeur : Jean Testeur')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Télécharger en Excel' })).toHaveAttribute('href', '/api/vehicules/rapport/excel?du=2026-12-01&au=2026-12-23&direction=4&chauffeur=8')
  expect(screen.getByRole('link', { name: 'PDF des véhicules' })).toHaveAttribute('href', '/api/vehicules/rapport/vehicules/pdf?du=2026-12-01&au=2026-12-23&direction=4&chauffeur=8')
  expect(screen.getByRole('link', { name: 'PDF du carburant' })).toHaveAttribute('href', '/api/vehicules/rapport/carburant/pdf?du=2026-12-01&au=2026-12-23&direction=4&chauffeur=8')
})

test("le chauffeur signale un problème sur le véhicule qui lui est confié", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/mes-vehicules': () => ({
      corps: { missions: [], vehicules: [{ id: 3, libelle: 'AA-3 · Nissan Patrol', kilometrage: 100, depuis: '2026-12-01', dernierReleve: null }] },
    }),
    'POST /api/vehicules/parc/3/signalements': () => ({ statut: 201 }),
  })
  afficher('/vehicules/mes-missions')
  await userEvent.click(await screen.findByRole('button', { name: 'Signaler un problème' }))
  const dialogue = screen.getByRole('dialog')
  await userEvent.selectOptions(within(dialogue).getByLabelText(/^Problème/), 'VOYANT')
  await userEvent.type(within(dialogue).getByLabelText(/remarqué/), "Voyant d'huile")
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Prévenir la logistique' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/parc/3/signalements')?.corps).toEqual({ type: 'VOYANT', description: "Voyant d'huile" })
})

test('la logistique règle la fréquence des entretiens en kilomètres et en mois', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/organigramme': () => ({ corps: [] }),
    'GET /api/vehicules/parametres': () => ({ corps: { serviceGestionnaireId: null, serviceGestionnaire: null, rappelKm: 500, rappelJours: 15, echeanceJours: 30, ecartConsommation: 25, version: 0 } }),
    'GET /api/vehicules/intervalles': () => ({ corps: [{ operation: 'VIDANGE', kilometres: 5000, mois: 6, propre: false }] }),
    'PUT /api/vehicules/intervalles': () => ({ corps: [] }),
  })
  afficher('/vehicules/parametres')
  const champ = await screen.findByLabelText('Vidange : tous les (km)')
  expect(champ).toHaveValue(5000)
  await waitFor(() => expect(champ).toBeEnabled())
  await userEvent.clear(champ)
  await userEvent.type(champ, '4000')
  await userEvent.click(screen.getByRole('button', { name: 'Enregistrer les fréquences' }))
  expect(await screen.findByText('Fréquences enregistrées.')).toBeInTheDocument()
  const corps = appels.find((a) => a.cle === 'PUT /api/vehicules/intervalles')?.corps as unknown[]
  expect(corps[0]).toMatchObject({ operation: 'VIDANGE', kilometres: 4000, mois: 6 })
  expect(corps).toHaveLength(4)
})

test("un gestionnaire dont le rôle porte sur une autre entité apprend pourquoi il ne voit rien", async () => {
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    'GET /api/vehicules/acces': () => ({ corps: { gerer: false, consulter: false, demander: false, valider: false, serviceDuParc: 'Service logistique' } }),
    'GET /api/vehicules/tableau-de-bord': () => ({ statut: 403, corps: { message: 'Refusé' } }),
  })
  afficher('/vehicules')
  expect(await screen.findByText(/Le parc est géré par : Service logistique/)).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Distribuer des bons' })).not.toBeInTheDocument()
})

test('la logistique enregistre un achat de bons, puis contrôle son coffre', async () => {
  const bon = { id: 7, valeur: 500, numero: '0102', etat: 'AU_STOCK', lieu: 'Au stock de la logistique.' }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/stock-bons': () => ({
      corps: {
        totaux: [{ valeur: 500, achetes: 10, auStock: 6, remis: 2, donnes: 1, perdus: 1 }],
        auStock: [{ valeur: 500, premier: '0102', dernier: '0107', nombre: 6 }],
        detenteurs: [{ nom: 'Direction des agréments', plages: [{ valeur: 500, premier: '0100', dernier: '0101', nombre: 2 }] }],
        lots: [{ id: 1, valeur: 500, premier: '0098', dernier: '0107', nombre: 10, dateAchat: '2026-12-01', fournisseur: null, facture: null, observations: null, auStock: 6 }],
        perdus: [],
      },
    }),
    'POST /api/vehicules/stock-bons/achats': () => ({ statut: 201, corps: { id: 2 } }),
    'POST /api/vehicules/stock-bons/controle': () => ({ corps: { presents: 5, manquants: [bon], inattendus: [], inconnus: [] } }),
    'POST /api/vehicules/stock-bons/numeros/7/perte': () => ({ corps: { ...bon, etat: 'PERDU' } }),
  })
  afficher('/vehicules/carburant?onglet=stock')
  expect(await screen.findByText('0102 à 0107')).toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer un achat de bons' }))
  let dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/^Valeur/), '1000')
  await userEvent.type(dialogue.getByLabelText(/^Premier/), 'A001')
  await userEvent.type(dialogue.getByLabelText(/^Dernier/), 'A050')
  expect(dialogue.getByText('50 bons')).toBeInTheDocument()
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/stock-bons/achats')?.corps).toMatchObject({ valeur: 1000, premier: 'A001', dernier: 'A050' })

  await userEvent.click(await screen.findByRole('button', { name: 'Contrôler le coffre' }))
  dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/^Valeur/), '500')
  await userEvent.type(dialogue.getByLabelText(/^Numéros/), '0103 à 0107')
  await userEvent.click(dialogue.getByRole('button', { name: 'Comparer' }))
  await userEvent.click(await dialogue.findByRole('button', { name: 'Déclarer ce bon perdu' }))
  expect(appels.some((a) => a.cle === 'POST /api/vehicules/stock-bons/numeros/7/perte')).toBe(true)
})

const incident = {
  id: 9, vehiculeId: 3, vehicule: 'SE-01 Toyota', type: 'ACCIDENT', date: '2026-12-20', lieu: 'Delmas 33', conducteurId: 4, conducteurNom: null,
  conducteur: 'Jean Louis', circonstances: 'Choc', degats: 'Pare-chocs', tiers: null, assurance: 'A_DECLARER', declareeLe: null, referenceAssurance: null,
  indemnite: null, cout: null, reparation: null, coutTotal: null, suite: null, closLe: null, auteur: 'Jean Louis', photos: [], version: 0,
}

test("le chauffeur déclare un accident ; si une photo échoue, le dossier n'est pas créé deux fois", async () => {
  let essais = 0
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/mes-vehicules': () => ({
      corps: { missions: [], vehicules: [{ id: 3, libelle: 'SE-01 Toyota', depuis: '2026-01-01', kilometrage: 100, dernierReleve: '2026-12-01' }] },
    }),
    'GET /api/vehicules/mes-incidents': () => ({ corps: [] }),
    'POST /api/vehicules/parc/3/incidents': () => ({ statut: 201, corps: incident }),
    'POST /api/vehicules/incidents/9/photos': () => (++essais === 2 ? { statut: 422, corps: { detail: 'Fichier refusé' } } : { statut: 201, corps: { id: 1 } }),
  })
  afficher('/vehicules/mes-missions')
  await userEvent.click(await screen.findByRole('button', { name: 'Accident ou panne' }))
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/passé/), 'ACCIDENT')
  await userEvent.type(dialogue.getByLabelText(/^Explication/), 'Choc')
  await userEvent.type(dialogue.getByLabelText(/^Dégâts/), 'Pare-chocs')
  const photo = (nom: string) => new File(['x'], nom, { type: 'image/png' })
  await userEvent.upload(dialogue.getByLabelText(/^Photos/), [photo('a.png'), photo('b.png')])
  await userEvent.click(dialogue.getByRole('button', { name: 'Déclarer' }))
  expect(await dialogue.findByText('Fichier refusé')).toBeInTheDocument()
  await userEvent.click(dialogue.getByRole('button', { name: 'Envoyer les photos' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(appels.filter((a) => a.cle === 'POST /api/vehicules/parc/3/incidents')).toHaveLength(1)
  expect(essais).toBe(3)
})

test('le directeur dont relève la logistique déclare une panne pour tout le parc, sans suivre le dossier', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_DEMANDE_VALIDER']) }),
    'GET /api/vehicules/acces': () => ({
      corps: { gerer: false, consulter: true, demander: false, valider: true, diriger: true, declarer: true },
    }),
    'GET /api/vehicules/incidents': () => ({ corps: [incident] }),
    'GET /api/vehicules/parc': () => ({ corps: [{ id: 3, immatriculation: 'SE-01', libelle: 'Toyota Hilux', statut: 'EN_SERVICE' }] }),
    'GET /api/vehicules/agents?q=': () => ({ corps: [] }),
    'POST /api/vehicules/parc/3/incidents': () => ({ statut: 201, corps: incident }),
  })
  afficher('/vehicules/incidents')
  await userEvent.click(await screen.findByRole('button', { name: 'Accident du 20/12/2026' }))
  expect(screen.queryByRole('button', { name: 'Assurance et frais' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Fermer' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Déclarer un accident ou une panne' }))
  const dialogue = within(await screen.findByRole('dialog'))
  expect(dialogue.getByText(/La logistique est prévenue/)).toBeInTheDocument()
  expect(dialogue.getByLabelText(/^Chauffeur/)).toBeInTheDocument()
  await userEvent.selectOptions(dialogue.getByLabelText(/passé/), 'PANNE')
  await userEvent.type(dialogue.getByLabelText(/^Explication/), 'Ne démarre plus')
  await userEvent.click(dialogue.getByRole('button', { name: 'Déclarer' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/parc/3/incidents')?.corps).toMatchObject({ type: 'PANNE' })
})

test("la logistique déclare l'accident à l'assurance avant de pouvoir clore le dossier", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/incidents': () => ({ corps: [incident] }),
    'PUT /api/vehicules/incidents/9/suivi': () => ({ corps: incident }),
  })
  afficher('/vehicules/incidents')
  await userEvent.click(await screen.findByRole('button', { name: 'Accident du 20/12/2026' }))
  expect(screen.queryByRole('button', { name: 'Clore le dossier' })).not.toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Assurance et frais' }))
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.selectOptions(dialogue.getByLabelText(/^Déclaration/), 'DECLAREE')
  await userEvent.type(dialogue.getByLabelText(/^Autres frais/), '1500')
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'PUT /api/vehicules/incidents/9/suivi')?.corps).toMatchObject({ assurance: 'DECLAREE', cout: 1500 })
})

test("les permis expirés et les chauffeurs sans permis se voient, et la logistique renouvelle", async () => {
  const permis = { id: 2, agentId: 4, agent: 'Jean Louis', numero: 'P-1', categorie: 'B', dateDelivrance: null, dateExpiration: '2026-12-01', observations: null, etat: 'DEPASSEE', version: 3 }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/permis': () => ({ corps: { permis: [permis], manquants: [{ agentId: 5, agent: 'Marie Paul' }] } }),
    'PUT /api/vehicules/permis/2': () => ({ corps: permis }),
  })
  afficher('/vehicules/permis')
  expect(await screen.findByText('Expiré')).toBeInTheDocument()
  expect(await screen.findByRole('button', { name: 'Enregistrer son permis' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Modifier' }))
  const dialogue = within(screen.getByRole('dialog'))
  const fin = dialogue.getByLabelText(/^Expire le/)
  await userEvent.clear(fin)
  await userEvent.type(fin, '2031-12-01')
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'PUT /api/vehicules/permis/2')?.corps).toMatchObject({ agentId: 4, dateExpiration: '2031-12-01', version: 3 })
})

test('la page des factures montre ce qui manque et permet de joindre la facture', async () => {
  const jour = '2026-12-10'
  const achat = { nature: 'PIECE', objetId: 4, date: jour, vehiculeId: 3, pour: 'SE-01 Toyota', objet: 'Batterie', fournisseur: 'Pièces Plus', numero: null, montant: 9000, factures: [] as object[] }
  const reparation = { ...achat, nature: 'REPARATION', objetId: 12, objet: 'Réparation : Freins', montant: 7500, factures: [{ id: 8, nom: 'garage.pdf', typeMime: 'application/pdf', taille: 10, retirable: false }] }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER', 'VEHICULES_CONSULTER']) }),
    ...acces(true, true),
    'GET /api/vehicules/parc': () => ({ corps: [] }),
    'GET /api/vehicules/factures?du=2026-12-01&au=2026-12-31': () => ({ corps: [achat, reparation] }),
    'POST /api/vehicules/factures/PIECE/4': () => {
      achat.factures = [{ id: 9, nom: 'batterie.pdf', typeMime: 'application/pdf', taille: 10, retirable: true }]
      return { statut: 201, corps: {} }
    },
  })
  afficher('/vehicules/factures?du=2026-12-01&au=2026-12-31')
  expect(await screen.findByText('1 sans facture')).toBeInTheDocument()

  // La facture d'une réparation vient de sa demande et, ajoutée un autre jour, ne se retire plus.
  await userEvent.click(screen.getByRole('button', { name: 'Voir la facture' }))
  expect(screen.getByRole('link', { name: 'garage.pdf' })).toHaveAttribute('href', '/api/vehicules/reparations/12/fichiers/8')
  expect(screen.queryByRole('button', { name: 'Retirer' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Fermer' }))

  await userEvent.click(screen.getByLabelText('Sans facture seulement'))
  expect(screen.queryByText('Réparation : Freins')).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Joindre' }))
  await userEvent.upload(screen.getByLabelText(/Ajouter la facture/), new File(['x'], 'batterie.pdf', { type: 'application/pdf' }))
  expect(await screen.findByRole('link', { name: 'batterie.pdf' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Retirer' })).toBeInTheDocument()
  expect(await screen.findByText('Aucune facture ne manque.')).toBeInTheDocument()
  expect(appels.filter((a) => a.cle.startsWith('POST'))).toHaveLength(1)
})

test("une facture refusée se renvoie sans enregistrer la pièce une seconde fois", async () => {
  let refuser = true
  const appels = serveurFactice({
    'POST /api/vehicules/parc/1/remplacements': () => ({ statut: 201, corps: { id: 5 } }),
    'POST /api/vehicules/factures/PIECE/5': () => (refuser ? { statut: 422, corps: { detail: 'Le fichier est vide.' } } : { statut: 201, corps: {} }),
  })
  let fait = false
  render(<DialogueRemplacement vehicule={{ id: 1, immatriculation: 'AA-1', kilometrage: 10 } as FicheVehicule} onFermer={() => {}} onFait={() => (fait = true)} />)
  await userEvent.upload(screen.getByLabelText(/Facture, scan ou photo/), new File(['x'], 'f.pdf', { type: 'application/pdf' }))
  await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }))
  expect(await screen.findByText('Le fichier est vide.')).toBeInTheDocument()
  refuser = false
  await userEvent.click(screen.getByRole('button', { name: 'Envoyer la facture' }))
  await waitFor(() => expect(fait).toBe(true))
  expect(appels.filter((a) => a.cle === 'POST /api/vehicules/parc/1/remplacements')).toHaveLength(1)
})

test('un permis se retrouve par le nom du chauffeur ou par son numéro', async () => {
  const p = { id: 2, agentId: 4, agent: 'Hérold Jean', numero: 'P-1', etat: 'A_VENIR' }
  serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_CONSULTER']) }),
    ...acces(true, false),
    'GET /api/vehicules/permis': () => ({ corps: { permis: [p, { ...p, id: 3, agentId: 5, agent: 'Marie Paul', numero: 'P-2' }], manquants: [] } }),
  })
  afficher('/vehicules/permis')
  const champ = await screen.findByRole('searchbox', { name: 'Rechercher un agent' })
  await userEvent.type(champ, 'jean herold')
  expect(screen.getByText('Hérold Jean')).toBeInTheDocument()
  expect(screen.queryByText('Marie Paul')).not.toBeInTheDocument()
  await userEvent.clear(champ)
  await userEvent.type(champ, 'p-2')
  expect(screen.getByText('Marie Paul')).toBeInTheDocument()
  await userEvent.type(champ, '9')
  expect(screen.getByText(/Aucun permis enregistré pour « p-29 »/)).toBeInTheDocument()
})

test("le chauffeur se choisit dans un seul champ, sauf s'il a déjà un permis", async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/permis': () => ({ corps: { permis: [{ id: 2, agentId: 4, agent: 'Jean Louis', numero: 'P-1', etat: 'A_VENIR' }], manquants: [] } }),
    'GET /api/vehicules/agents?q=': () => ({
      corps: [
        { id: 4, matricule: 'M-4', nomComplet: 'Jean Louis', direction: null },
        { id: 5, matricule: 'M-5', nomComplet: 'Marie Paul', direction: 'Logistique' },
      ],
    }),
    'POST /api/vehicules/permis': () => ({ statut: 201, corps: {} }),
  })
  afficher('/vehicules/permis')
  await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer un permis' }))
  const dialogue = within(screen.getByRole('dialog'))
  const champ = dialogue.getByRole<HTMLInputElement>('combobox', { name: /Chauffeur/ })
  await userEvent.click(champ)
  await userEvent.click(await dialogue.findByRole('option', { name: /Permis déjà enregistré/ }))
  expect(champ).toHaveValue('')
  await userEvent.keyboard('{ArrowDown}{ArrowDown}{Enter}')
  expect(champ).toHaveValue('Marie Paul (M-5)')
  expect(champ.validationMessage).toBe('')
  await userEvent.type(dialogue.getByLabelText(/^Numéro/), 'P-9')
  await userEvent.type(dialogue.getByLabelText(/^Expire le/), '2031-12-01')
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/permis')?.corps).toMatchObject({ agentId: 5, numero: 'P-9' })
})

test('le coût total additionne les années, sans déduire le remboursement', () => {
  const cout = (carburant: number, rembourse: number) => ({ carburant, entretien: 100, pieces: 0, assurance: 0, papiers: 0, accidents: 0, total: carburant + 100, rembourse })
  render(<TableauCouts titre="Année" lignes={[{ cle: 2026, libelle: 2026, cout: cout(400, 50) }, { cle: 2025, libelle: 2025, cout: cout(200, 0) }]} />)
  const total = within(screen.getByRole('row', { name: /^Total/ }))
  expect(total.getByText(/^800/)).toBeInTheDocument()
  expect(total.getByText(/^Remboursé : 50/)).toBeInTheDocument()
})

test("un scan refusé se renvoie sans créer le papier une seconde fois", async () => {
  let refuser = true
  const appels = serveurFactice({
    'POST /api/vehicules/parc/1/documents': () => ({ statut: 201, corps: { id: 7 } }),
    'POST /api/vehicules/documents/7/scans': () => (refuser ? { statut: 422, corps: { detail: 'Le fichier est vide.' } } : { statut: 201, corps: { id: 1 } }),
  })
  let fait = false
  render(<DialogueDocument vehicule={{ id: 1, immatriculation: 'AA-1', photo: null } as FicheVehicule} onFermer={() => {}} onFait={() => (fait = true)} />)
  await userEvent.type(screen.getByLabelText(/Expire le/), '2027-12-31')
  await userEvent.upload(screen.getByLabelText(/Scan ou photo/), new File(['x'], 'assurance.pdf', { type: 'application/pdf' }))
  await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }))
  expect(await screen.findByText('Le fichier est vide.')).toBeInTheDocument()
  expect(fait).toBe(false)
  refuser = false
  await userEvent.click(screen.getByRole('button', { name: 'Envoyer les scans' }))
  await waitFor(() => expect(fait).toBe(true))
  expect(appels.filter((a) => a.cle === 'POST /api/vehicules/parc/1/documents')).toHaveLength(1)
})

const reparation = {
  id: 12, vehiculeId: 3, vehicule: 'SE-01 Toyota', statutVehicule: 'HORS_SERVICE', kilometrage: 100, date: '2026-12-23', probleme: 'Freins', immobilise: true,
  demandeur: 'Jean Louis', statut: 'DEMANDEE', garage: null, travaux: null, devis: null, reservee: false, signeeParDelegation: false, auGarage: null, photos: [], scansDevis: [],
  factures: [], etapes: [{ nature: 'DEMANDE', auteur: 'Jean Louis', date: '2026-12-23T15:00:00Z', commentaire: null }],
  actions: {
    modifier: false, annuler: true, chiffrer: true, valider: false, refuser: true, reserver: false, leverReserve: false, reviser: false, demarrer: false,
    terminer: false, joindre: ['PHOTO', 'DEVIS'],
  },
  version: 0,
}

test('le chauffeur demande une réparation, puis suit sa demande', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session([]) }),
    'GET /api/vehicules/reparations': () => ({ corps: [] }),
    'GET /api/vehicules/reparations/vehicules': () => ({ corps: [{ id: 3, libelle: 'SE-01 Toyota' }] }),
    'POST /api/vehicules/parc/3/reparations': () => ({ statut: 201, corps: reparation }),
    'GET /api/vehicules/reparations/12': () => ({ corps: reparation }),
  })
  afficher('/vehicules/reparations')
  expect(await screen.findByText('Aucune demande en cours.')).toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Demander une réparation' }))
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.type(dialogue.getByLabelText(/^Problème/), 'Freins')
  await userEvent.click(dialogue.getByLabelText(/ne peut plus rouler/))
  await userEvent.click(dialogue.getByRole('button', { name: 'Envoyer la demande' }))
  expect(await screen.findByText('Demande de réparation n° 12')).toBeInTheDocument()
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/parc/3/reparations')?.corps).toMatchObject({ probleme: 'Freins', immobilise: true })
})

test('la logistique enregistre le devis ; seuls les boutons permis sont montrés', async () => {
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_GERER']) }),
    ...acces(true, true),
    'GET /api/vehicules/reparations/12': () => ({ corps: reparation }),
    'PUT /api/vehicules/reparations/12/devis': () => ({ corps: reparation }),
  })
  afficher('/vehicules/reparations/12')
  await userEvent.click(await screen.findByRole('button', { name: 'Enregistrer le devis' }))
  expect(screen.queryByRole('button', { name: 'Accorder' })).not.toBeInTheDocument()
  const dialogue = within(screen.getByRole('dialog'))
  await userEvent.type(dialogue.getByLabelText(/^Garage/), 'Garage Central')
  await userEvent.type(dialogue.getByLabelText(/^Montant du devis/), '12500,50')
  await userEvent.click(dialogue.getByRole('button', { name: 'Enregistrer' }))
  expect(appels.find((a) => a.cle === 'PUT /api/vehicules/reparations/12/devis')?.corps).toMatchObject({
    garage: 'Garage Central', travaux: 'Freins', devis: 12500.5, version: 0,
  })
})

test('celui qui remet compare la signature avec celle du dossier et explique son doute', async () => {
  const bon = { id: 9, numero: 'BC-2026-0009', vehiculeId: 1, bienId: null, beneficiaire: 'AA-1 Toyota Hilux', directionId: 4, date: '2026-12-28', montant: 1000, coupures: { 500: 2 }, retirePar: 'Jean Louis', retireParId: 7, aSigner: true, version: 0 }
  const appels = serveurFactice({
    'GET /api/auth/session': () => ({ corps: session(['VEHICULES_BONS_ENTITE']) }),
    'GET /api/vehicules/mes-bons': () => ({
      corps: { entites: [{ id: 4, libelle: 'Direction des agréments', solde: {} }], vehicules: [], recus: [], donnes: [bon], personnels: [], aConfirmer: [] },
    }),
    'GET /api/vehicules/bons/9/signature/modele?agentId=7': () => ({
      corps: { agentId: 7, signatureId: 3, signature: 'data:image/png;base64,AA==', enregistreeLe: '2026-12-28T15:00:00Z', photo: null },
    }),
    'POST /api/vehicules/bons/9/signature': () => ({ statut: 201, corps: {} }),
  })
  afficher('/vehicules/mes-bons')
  await userEvent.click(await screen.findByRole('button', { name: 'Faire signer' }))
  const dialogue = screen.getByRole('dialog')
  expect(await within(dialogue).findByAltText('Signature du dossier')).toBeInTheDocument()
  // Rien n'est choisi d'avance : SIGA ne décide pas à la place de celui qui remet.
  expect(within(dialogue).getByLabelText(/Oui, une petite différence/)).not.toBeChecked()
  await userEvent.click(within(dialogue).getByLabelText("J'ai un doute"))
  await userEvent.type(within(dialogue).getByLabelText(/Pourquoi remettre/), 'Mission urgente')
  await userEvent.click(within(dialogue).getByRole('button', { name: 'Signer' }))
  expect(appels.find((a) => a.cle === 'POST /api/vehicules/bons/9/signature')?.corps).toMatchObject({
    agentId: 7,
    signatureRhId: 3,
    comparaison: 'A_VERIFIER',
    motif: 'Mission urgente',
  })
})
