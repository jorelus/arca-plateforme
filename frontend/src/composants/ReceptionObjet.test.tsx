import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { serveurFactice } from '../test/serveurFactice.ts'
import ReceptionObjet from './ReceptionObjet.tsx'
import type { EtatRemise } from './receptions.ts'

const etat: EtatRemise = {
  id: 3,
  beneficiaire: 'Marie Pierre',
  contenu: 'ARCA-INF-2026-0001 · Ordinateur portable',
  agentId: 9,
  agent: 'Marie Pierre',
  aSigner: true,
  signee: false,
  aVerifier: false,
  remettre: false,
  confirmer: false,
}
const URL = '/api/receptions/affectations/3'

test("l'agent confirme la réception de son bien avec son mot de passe", async () => {
  const appels = serveurFactice({ [`POST ${URL}/confirmation`]: () => ({ statut: 201, corps: null }) })
  const onFait = vi.fn()
  render(<ReceptionObjet objet="affectations" etat={{ ...etat, confirmer: true }} onFait={onFait} />)
  expect(screen.queryByRole('button', { name: 'Faire signer' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Confirmer la réception' }))
  expect(screen.getByRole('dialog', { name: 'Confirmer la réception du bien' })).toHaveTextContent('Ordinateur portable')
  await userEvent.type(document.querySelector<HTMLInputElement>('[role=dialog] input')!, 'MotDePasse-2026')
  await userEvent.click(screen.getAllByRole('button', { name: 'Confirmer la réception' }).at(-1)!)
  await vi.waitFor(() => expect(onFait).toHaveBeenCalled())
  expect(appels.find((a) => a.cle === `POST ${URL}/confirmation`)?.corps).toMatchObject({ signature: 'MotDePasse-2026' })
})

test('une remise qui vient d’être enregistrée ouvre la signature, avec celle du dossier à comparer', async () => {
  serveurFactice({
    [`GET ${URL}/agents?q=`]: () => ({ corps: [{ id: 9, matricule: 'PIEM-00012', nomComplet: 'Marie Pierre', direction: null }] }),
    [`GET ${URL}/signature/modele?agentId=9`]: () => ({
      corps: { agentId: 9, signatureId: 2, signature: 'data:image/png;base64,AA==', enregistreeLe: '2026-12-28T15:00:00Z', photo: null },
    }),
  })
  render(<ReceptionObjet objet="affectations" etat={{ ...etat, remettre: true }} ouvrir onFait={() => {}} />)
  expect(screen.getByRole('dialog', { name: 'Signer la réception du bien' })).toBeInTheDocument()
  expect(await screen.findByAltText('Signature du dossier')).toBeInTheDocument()
})

test('ne montre rien pour une remise qui ne se signe pas', () => {
  const { container } = render(<ReceptionObjet objet="services" etat={undefined} onFait={() => {}} />)
  expect(container).toBeEmptyDOMElement()
})
