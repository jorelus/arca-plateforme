import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import ChoixListe from './ChoixListe.tsx'
import { correspond } from './recherche.ts'

const options = [
  { id: 1, libelle: 'Paul Chef', detail: 'Chef de service' },
  { id: 2, libelle: 'René Élie', detail: 'Directeur' },
  { id: 3, libelle: 'Jean Absent', detail: 'Directeur', empechement: 'En congé' },
]

/** Formulaire d'essai qui affiche la valeur choisie. */
function Essai() {
  const [valeur, setValeur] = useState<number | null>(null)
  return (
    <>
      <ChoixListe libelle="Évaluateur" options={options} valeur={valeur} onChange={setValeur} requis />
      <output>{valeur ?? 'personne'}</output>
    </>
  )
}

describe('ChoixListe', () => {
  it('filtre et choisit dans un seul champ, sans tenir compte des accents', async () => {
    render(<Essai />)
    const champ = screen.getByRole('combobox', { name: /Évaluateur/ })
    await userEvent.click(champ)
    expect(screen.getAllByRole('option')).toHaveLength(3)
    // La fonction sert aussi à chercher.
    await userEvent.type(champ, 'directeur rene')
    expect(screen.getAllByRole('option')).toHaveLength(1)
    await userEvent.click(screen.getByRole('option', { name: /René Élie/ }))
    expect(champ).toHaveValue('René Élie')
    expect(champ).toBeValid()
    expect(screen.getByRole('status')).toHaveTextContent('2')
  })

  it("refuse un texte qui n'est pas choisi dans la liste et une ligne empêchée", async () => {
    render(<Essai />)
    const champ = screen.getByRole('combobox', { name: /Évaluateur/ })
    await userEvent.type(champ, 'absent')
    await userEvent.click(screen.getByRole('option', { name: /En congé/ }))
    expect(champ).toBeInvalid()
    expect(screen.getByRole('status')).toHaveTextContent('personne')
  })
})

it('retrouve chaque mot, dans tout ordre, et garde tout sans recherche', () => {
  expect(correspond('elie REN', 'René Élie', null)).toBe(true)
  expect(correspond('marie', 'René Élie')).toBe(false)
  expect(correspond('  ', 'René Élie')).toBe(true)
})
