/** Accès à l'API REST : cookie de session, jeton CSRF et erreurs en français. */

export class ErreurApi extends Error {
  readonly statut: number
  readonly code?: string
  readonly champs?: Record<string, string>

  constructor(statut: number, message: string, code?: string, champs?: Record<string, string>) {
    super(message)
    this.statut = statut
    this.code = code
    this.champs = champs
  }
}

/** Émis quand le serveur répond 401 hors connexion : la session a expiré. */
export const EVENEMENT_SESSION_EXPIREE = 'arca:session-expiree'
/** Émis à chaque réponse du serveur : la session vient d'être prolongée. */
export const EVENEMENT_ACTIVITE = 'arca:activite'

function lireCookie(nom: string): string | undefined {
  return document.cookie
    .split('; ')
    .find((c) => c.startsWith(nom + '='))
    ?.split('=')[1]
}

export async function requete<T>(methode: string, url: string, corps?: unknown): Promise<T> {
  const entetes: Record<string, string> = { Accept: 'application/json' }
  const fichier = corps instanceof FormData
  if (corps !== undefined && !fichier) entetes['Content-Type'] = 'application/json'
  const jeton = lireCookie('XSRF-TOKEN')
  if (jeton && methode !== 'GET') entetes['X-XSRF-TOKEN'] = decodeURIComponent(jeton)

  let reponse: Response
  try {
    reponse = await fetch(url, {
      method: methode,
      headers: entetes,
      credentials: 'same-origin',
      body: corps === undefined ? undefined : fichier ? corps : JSON.stringify(corps),
    })
  } catch {
    throw new ErreurApi(0, 'Le serveur ne répond pas. Vérifiez la connexion au réseau.')
  }

  window.dispatchEvent(new Event(EVENEMENT_ACTIVITE))

  if (reponse.status === 401 && !url.startsWith('/api/auth/')) {
    window.dispatchEvent(new Event(EVENEMENT_SESSION_EXPIREE))
  }
  if (!reponse.ok) {
    let detail = 'Une erreur est survenue.'
    let code: string | undefined
    let champs: Record<string, string> | undefined
    try {
      const pb = await reponse.json()
      detail = pb.detail ?? detail
      code = pb.code
      champs = pb.champs
    } catch {
      if (reponse.status === 403) detail = "Vous n'avez pas la permission d'effectuer cette action."
    }
    throw new ErreurApi(reponse.status, detail, code, champs)
  }
  if (reponse.status === 204) return undefined as T
  return (await reponse.json()) as T
}

export const api = {
  get: <T>(url: string) => requete<T>('GET', url),
  post: <T>(url: string, corps?: unknown) => requete<T>('POST', url, corps ?? {}),
  put: <T>(url: string, corps?: unknown) => requete<T>('PUT', url, corps ?? {}),
  supprimer: <T>(url: string) => requete<T>('DELETE', url),
  /** Envoie un fichier (champ « fichier ») en multipart/form-data. */
  televerser: <T>(url: string, fichier: File) => {
    const donnees = new FormData()
    donnees.append('fichier', fichier)
    return requete<T>('POST', url, donnees)
  },
}
