import { useCallback, useEffect, useState } from 'react'
import { api, ErreurApi } from '../api/client.ts'

/** Charge une ressource de l'API et permet de la recharger après une modification. */
export function useDonnees<T>(url: string | null) {
  const [donnees, setDonnees] = useState<T | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [version, setVersion] = useState(0)

  useEffect(() => {
    if (!url) return
    let annule = false
    api
      .get<T>(url)
      .then((d) => {
        if (!annule) {
          setDonnees(d)
          setErreur(null)
        }
      })
      .catch((e) => !annule && setErreur(messageErreur(e)))
    return () => {
      annule = true
    }
  }, [url, version])

  const recharger = useCallback(() => setVersion((v) => v + 1), [])
  return { donnees, erreur, recharger }
}

export function messageErreur(e: unknown): string {
  return e instanceof ErreurApi ? e.message : 'Une erreur est survenue.'
}

/** Date ISO (AAAA-MM-JJ) affichée en JJ/MM/AAAA. */
export function dateFr(iso: string | null | undefined): string {
  if (!iso) return ''
  const [a, m, j] = iso.slice(0, 10).split('-')
  return `${j}/${m}/${a}`
}

/** Instant affiché à l'heure d'Haïti (ENF-07). */
export function dateHeureFr(iso: string | null | undefined): string {
  if (!iso) return ''
  return new Date(iso).toLocaleString('fr-FR', { timeZone: 'America/Port-au-Prince' })
}

/** Date du jour à l'heure d'Haïti, au format AAAA-MM-JJ. */
export function aujourdhuiIso(): string {
  return new Date().toLocaleDateString('en-CA', { timeZone: 'America/Port-au-Prince' })
}
