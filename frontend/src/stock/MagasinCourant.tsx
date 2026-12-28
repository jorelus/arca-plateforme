import { useState, type FormEvent, type ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import type { MagasinVue } from './types.ts'

/**
 * Choisit le magasin affiché : celui de l'adresse (?magasin=), sinon le premier visible.
 * En V1 il n'y en a qu'un (D-30) ; s'il n'existe pas encore, le gestionnaire peut l'ouvrir ici.
 */
export default function MagasinCourant({ children }: { children: (magasin: MagasinVue) => ReactNode }) {
  const [params, setParams] = useSearchParams()
  const { donnees: magasins, erreur, recharger } = useDonnees<MagasinVue[]>('/api/stock/magasins')
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!magasins) return <p className="chargement">Chargement…</p>
  const actifs = magasins.filter((m) => m.actif)
  if (actifs.length === 0) return <OuvertureMagasin onCree={recharger} />
  const choisi = actifs.find((m) => String(m.id) === params.get('magasin')) ?? actifs[0]
  return (
    <>
      {actifs.length > 1 && (
        <div className="filtres">
          <label>
            Magasin
            <select
              value={choisi.id}
              onChange={(e) => {
                const p = new URLSearchParams(params)
                p.set('magasin', e.target.value)
                setParams(p)
              }}
            >
              {actifs.map((m) => (
                <option key={m.id} value={m.id}>{m.libelle}</option>
              ))}
            </select>
          </label>
        </div>
      )}
      {children(choisi)}
    </>
  )
}

/** Ouverture du premier magasin ; sans le droit de le faire, un simple message s'affiche. */
function OuvertureMagasin({ onCree }: { onCree: () => void }) {
  const { aPermission, etat } = useAuth()
  const [code, setCode] = useState('MAG-CENTRAL')
  const [libelle, setLibelle] = useState('Magasin central')
  const [erreur, setErreur] = useState<string | null>(null)
  if (!aPermission('STOCK_MAGASIN_GERER')) {
    return <p className="alerte alerte-info">Aucun magasin n'est encore ouvert.</p>
  }
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post('/api/stock/magasins', { code, libelle, directionId: etat.utilisateur?.directionId })
      onCree()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <form className="formulaire-etroit" onSubmit={soumettre}>
      <p className="alerte alerte-info">
        Aucun magasin n'est encore ouvert. Ouvrez-le : il sera rattaché à votre service, qui en assure la gestion.
      </p>
      <label>
        Code
        <input value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} required />
      </label>
      <label>
        Libellé
        <input value={libelle} onChange={(e) => setLibelle(e.target.value)} required />
      </label>
      {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
      <div className="actions">
        <button type="submit">Ouvrir le magasin</button>
      </div>
    </form>
  )
}
