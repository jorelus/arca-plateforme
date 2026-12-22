import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { serveurFactice } from '../test/serveurFactice.ts'
import FicheDossier from './FicheDossier.tsx'
import { age, plusMois, typesPossibles, type DroitsDossier } from './familleCarriere.ts'
import type { DossierVue, StatutEmploi } from './types.ts'

const dossier = (statutEmploi: StatutEmploi) =>
  ({
    agent: {
      id: 5, matricule: 'PIEM-00012', nom: 'Pierre', prenom: 'Marie', statut: 'ACTIF', statutEmploi,
      dateEntree: '2026-08-31', poste: 'Comptable', personneAPrevenir: 'Jean (frère)', telephoneUrgence: '+509 3700-0000',
    },
    periodes: [],
    anciennete: { annees: 0, mois: 3 },
    modifiable: true,
  }) as unknown as DossierVue

const drh: DroitsDossier = { gerer: true, modifier: true, supprimer: true, proposer: false }
const gestionnaire: DroitsDossier = { gerer: true, modifier: false, supprimer: false, proposer: true }
const anna = {
  id: 9, lien: 'ENFANT', nom: 'Pierre', prenom: 'Anna', sexe: 'F', dateNaissance: '2018-05-02', telephone: '+509 3712-3456',
  aCharge: true, observations: null, version: 0,
}
const vide = { evenements: [], position: null }

afterEach(() => vi.unstubAllGlobals())

describe('Famille et carrière du dossier', () => {
  it('calcule les âges, les échéances de stage et les événements possibles', () => {
    expect(age('2018-05-02', '2026-05-01')).toBe(7)
    expect(age('2018-05-02', '2026-05-02')).toBe(8)
    expect(plusMois('2026-08-31', 6)).toBe('2027-02-28')
    expect(typesPossibles('CONTRACTUEL')).not.toContain('DETACHEMENT')
    expect(typesPossibles('FONCTIONNAIRE')).toContain('DISPONIBILITE')
  })

  it('montre la famille en lecture seule à l’agent', async () => {
    serveurFactice({
      'GET /api/rh/agents/5/carriere': () => ({ corps: vide }),
      'GET /api/rh/agents/5/proches': () => ({ corps: [anna] }),
    })
    render(<FicheDossier dossier={dossier('FONCTIONNAIRE')} />)
    await userEvent.click(screen.getByRole('tab', { name: 'Identité et famille' }))
    expect(await screen.findByRole('heading', { name: 'Anna Pierre' })).toBeInTheDocument()
    expect(screen.getByText('1 personne à charge')).toBeInTheDocument()
    // Le contact d'urgence n'est affiché qu'à un endroit : les coordonnées.
    expect(screen.getAllByText('Jean (frère), +509 3700-0000')).toHaveLength(1)
    expect(screen.queryByRole('button', { name: /Ajouter|Modifier|Retirer/ })).toBeNull()
  })

  it('envoie une demande quand le gestionnaire corrige un proche', async () => {
    const appels = serveurFactice({
      'GET /api/rh/agents/5/carriere': () => ({ corps: vide }),
      'GET /api/rh/agents/5/proches': () => ({ corps: [anna] }),
      'POST /api/rh/agents/5/proches/9/demandes-modification': () => ({ statut: 201, corps: {} }),
    })
    const onDemande = vi.fn()
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier('FONCTIONNAIRE')} droits={gestionnaire} onDemande={onDemande} />)
    await u.click(screen.getByRole('tab', { name: 'Identité et famille' }))
    await u.click(await screen.findByRole('button', { name: 'Demander une modification' }))
    await u.type(screen.getByLabelText('Prénom'), 'belle')
    await u.click(screen.getByRole('button', { name: 'Envoyer la demande' }))
    await waitFor(() => expect(onDemande).toHaveBeenCalled())
    expect(appels.at(-1)!.corps).toMatchObject({ saisie: { prenom: 'Annabelle', aCharge: true }, motif: null })
  })

  it('titularise un stagiaire et met à jour le dossier', async () => {
    const appels = serveurFactice({
      'GET /api/rh/agents/5/carriere': () => ({ corps: vide }),
      'POST /api/rh/agents/5/carriere': () => ({ statut: 201, corps: {} }),
    })
    const onDossierModifie = vi.fn()
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier('STAGIAIRE')} droits={drh} onDossierModifie={onDossierModifie} />)
    await u.click(screen.getByRole('tab', { name: /Carrière/ }))
    expect(await screen.findByText(/titularisation possible à partir du 30\/11\/2026/)).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Ajouter un événement' }))
    const f = within(screen.getByRole('dialog'))
    await u.type(f.getByLabelText("Date d'effet"), '2020-01-15')
    expect(f.getByRole('checkbox', { name: /statut «\sFonctionnaire\s»/ })).toBeChecked()
    await u.click(f.getByRole('button', { name: 'Ajouter' }))
    await waitFor(() => expect(onDossierModifie).toHaveBeenCalled())
    expect(appels.find((x) => x.cle.startsWith('POST'))!.corps).toMatchObject({
      type: 'TITULARISATION', dateEffet: '2020-01-15', appliquerAuDossier: true,
    })
  })

  it('signale un détachement échu et la règle de la disponibilité', async () => {
    serveurFactice({
      'GET /api/rh/agents/5/carriere': () => ({
        corps: { evenements: [], position: { type: 'DETACHEMENT', depuis: '2024-01-01', jusquau: '2025-12-31', echue: true } },
      }),
    })
    const u = userEvent.setup()
    render(<FicheDossier dossier={dossier('FONCTIONNAIRE')} droits={drh} />)
    expect(await screen.findByText('En détachement, échéance passée le 31/12/2025')).toBeInTheDocument()
    expect(screen.queryByText('En activité')).toBeNull()
    await u.click(screen.getByRole('tab', { name: /Carrière/ }))
    await u.click(screen.getByRole('button', { name: 'Ajouter un événement' }))
    await u.selectOptions(screen.getByLabelText('Événement'), 'DISPONIBILITE')
    await u.selectOptions(screen.getByLabelText('Motif de la disponibilité'), 'CONVENANCES')
    expect(screen.getByText(/renouvelable une seule fois/)).toBeInTheDocument()
  })
})
