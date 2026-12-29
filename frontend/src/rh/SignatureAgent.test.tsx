import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import { serveurFactice } from '../test/serveurFactice.ts'
import SignatureAgent from './SignatureAgent.tsx'

const image = 'data:image/png;base64,AA=='
const signatures = [
  { id: 2, image, motif: 'Nouvelle signature', enregistreeLe: '2026-12-28T15:00:00Z', remplaceeLe: null },
  { id: 1, image, motif: null, enregistreeLe: '2025-01-10T15:00:00Z', remplaceeLe: '2026-12-28T15:00:00Z' },
]
const droits = { gerer: true, modifier: false, supprimer: false, proposer: true }

test('le gestionnaire RH enregistre la première signature, mais ne la remplace pas', async () => {
  serveurFactice({
    'GET /api/rh/agents/1/signatures': () => ({ corps: [] }),
    'GET /api/rh/agents/2/signatures': () => ({ corps: signatures }),
  })
  const { unmount } = render(<SignatureAgent agentId={1} droits={droits} />)
  expect(await screen.findByRole('button', { name: 'Enregistrer la signature' })).toBeInTheDocument()
  unmount()
  render(<SignatureAgent agentId={2} droits={droits} />)
  expect(await screen.findByAltText("Signature de l'agent")).toBeInTheDocument()
  expect(screen.getByText('Anciennes signatures (1)')).toBeInTheDocument()
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
})
