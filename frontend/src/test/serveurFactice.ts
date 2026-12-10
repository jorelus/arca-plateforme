import { vi } from 'vitest'

type Gestionnaire = (corps: unknown) => { statut?: number; corps?: unknown }

/** Remplace fetch par des réponses prévues, par « MÉTHODE url ». */
export function serveurFactice(routes: Record<string, Gestionnaire>) {
  const appels: { cle: string; corps: unknown }[] = []
  const fetchFactice = vi.fn(async (url: string, init?: RequestInit) => {
    const cle = `${init?.method ?? 'GET'} ${url}`
    const corps = init?.body instanceof FormData ? init.body : init?.body ? JSON.parse(init.body as string) : undefined
    appels.push({ cle, corps })
    const gestionnaire = routes[cle]
    if (!gestionnaire) return new Response(null, { status: 404 })
    const { statut = 200, corps: reponse } = gestionnaire(corps)
    return new Response(reponse === undefined ? null : JSON.stringify(reponse), {
      status: statut,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchFactice)
  return appels
}
