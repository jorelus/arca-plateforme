import { useState } from 'react'
import { CarteFiche, Ligne } from '../composants/Fiche.tsx'
import { Requis } from '../composants/Formulaire.tsx'
import { montantGourdes } from './formats.ts'
import { LIBELLES_PERIODICITE, type AgentDetail, type Periodicite } from './types.ts'

/** Une prime en cours de saisie. */
export interface PrimeSaisie {
  cle: number
  libelle: string
  montant: string
  periodicite: Periodicite
}

/** Primes d'un agent dans le formulaire du dossier : une ligne par prime. */
export function ChampPrimes({ primes, onChange }: { primes: PrimeSaisie[]; onChange: (p: PrimeSaisie[]) => void }) {
  // Modifie une prime de la liste.
  const changer = (cle: number, valeurs: Partial<PrimeSaisie>) =>
    onChange(primes.map((p) => (p.cle === cle ? { ...p, ...valeurs } : p)))
  return (
    <div className="pleine-largeur">
      {primes.map((p, i) => (
        <div key={p.cle} className="ligne-prime" role="group" aria-label={`Prime ${i + 1}`}>
          <label>
            <span>
              Intitulé de la prime
              <Requis />
            </span>
            <input
              value={p.libelle}
              required
              maxLength={100}
              placeholder="Ex. : Responsabilité, transport"
              onChange={(e) => changer(p.cle, { libelle: e.target.value })}
            />
          </label>
          <label>
            <span>
              Montant (HTG)
              <Requis />
            </span>
            <input
              type="number"
              min="0.01"
              step="0.01"
              required
              value={p.montant}
              onChange={(e) => changer(p.cle, { montant: e.target.value })}
            />
          </label>
          <label>
            Périodicité
            <select value={p.periodicite} onChange={(e) => changer(p.cle, { periodicite: e.target.value as Periodicite })}>
              {Object.entries(LIBELLES_PERIODICITE).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </label>
          <button type="button" className="lien" onClick={() => onChange(primes.filter((x) => x.cle !== p.cle))}>
            Retirer cette prime
          </button>
        </div>
      ))}
      <button
        type="button"
        className="secondaire"
        onClick={() => onChange([...primes, { cle: Date.now(), libelle: '', montant: '', periodicite: 'MENSUELLE' }])}
      >
        Ajouter une prime
      </button>
    </div>
  )
}

/** Numéro de carte masqué, sauf les 4 derniers chiffres, avec un bouton pour le lire en entier. */
function NumeroCarte({ numero }: { numero: string }) {
  const [visible, setVisible] = useState(false)
  return (
    <>
      <code className="code-entite">{visible ? numero.replace(/(\d{4})(?=\d)/g, '$1 ') : `•••• ${numero.slice(-4)}`}</code>{' '}
      <button type="button" className="lien" onClick={() => setVisible(!visible)}>
        {visible ? 'Masquer le numéro' : 'Afficher le numéro'}
      </button>
    </>
  )
}

/** Salaire, carte de débit et primes, sur la fiche en lecture. */
export function CarteRemuneration({ agent: a, masquee }: { agent: AgentDetail; masquee: boolean }) {
  if (masquee) {
    return (
      <CarteFiche titre="Rémunération" icone="argent" teinte="vert" sousTitre="Salaire, carte de débit et primes">
        <Ligne libelle="Accès">Masquée pendant l'aperçu du compte</Ligne>
      </CarteFiche>
    )
  }
  return (
    <CarteFiche titre="Rémunération" icone="argent" teinte="vert" sousTitre="Salaire, carte de débit et primes">
      <Ligne libelle="Salaire mensuel">{a.salaireMensuel != null && montantGourdes(a.salaireMensuel)}</Ligne>
      <Ligne libelle="Carte de débit">{a.carteNumero && <NumeroCarte numero={a.carteNumero} />}</Ligne>
      <Ligne libelle="Banque de la carte">{a.carteBanque}</Ligne>
      <Ligne libelle="Versé sur la carte">{a.carteMontant != null && `${montantGourdes(a.carteMontant)} par mois`}</Ligne>
      <Ligne libelle="Primes">
        {a.primes && a.primes.length > 0 && (
          <ul className="liste-primes">
            {a.primes.map((p, i) => (
              <li key={i}>
                {p.libelle} : {montantGourdes(p.montant)}{' '}
                <span className="discret">({LIBELLES_PERIODICITE[p.periodicite].toLowerCase()})</span>
              </li>
            ))}
          </ul>
        )}
      </Ligne>
    </CarteFiche>
  )
}
