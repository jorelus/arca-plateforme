/** Accès à l'API REST : cookie de session, jeton CSRF et erreurs en français. */

/** Erreur renvoyée par le serveur : statut HTTP, code, message et erreurs par champ. */
export class ErreurApi extends Error {
  readonly statut: number
  readonly code?: string
  readonly champs?: Record<string, string>
  /** Réponse d'erreur complète (propriétés propres à l'erreur, comme les fiches en doublon). */
  readonly details: Record<string, unknown>

  constructor(statut: number, message: string, code?: string, champs?: Record<string, string>,
    details: Record<string, unknown> = {}) {
    super(message)
    this.statut = statut
    this.code = code
    this.champs = champs
    this.details = details
  }
}

/** Émis quand le serveur répond 401 hors connexion : la session a expiré. */
export const EVENEMENT_SESSION_EXPIREE = 'arca:session-expiree'
/** Émis à chaque réponse du serveur : la session vient d'être prolongée. */
export const EVENEMENT_ACTIVITE = 'arca:activite'

/** Valeur d'un cookie, ou undefined s'il n'existe pas. */
function lireCookie(nom: string): string | undefined {
  return document.cookie
    .split('; ')
    .find((c) => c.startsWith(nom + '='))
    ?.split('=')[1]
}

/** Envoie une requête, avec le jeton CSRF pour toute écriture. Un FormData part tel quel, le reste en JSON. */
async function envoyer(methode: string, url: string, corps: unknown, accept: string): Promise<Response> {
  const entetes: Record<string, string> = { Accept: accept }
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
    let details: Record<string, unknown> = {}
    try {
      const pb = await reponse.json()
      detail = pb.detail ?? detail
      code = pb.code
      champs = pb.champs
      details = pb
    } catch {
      if (reponse.status === 403) detail = "Vous n'avez pas la permission d'effectuer cette action."
    }
    throw new ErreurApi(reponse.status, detail, code, champs, details)
  }
  return reponse
}

export async function requete<T>(methode: string, url: string, corps?: unknown): Promise<T> {
  const reponse = await envoyer(methode, url, corps, 'application/json')
  if (reponse.status === 204) return undefined as T
  return (await reponse.json()) as T
}

/** Document renvoyé par le serveur (PDF d'un certificat, par exemple), avec ses en-têtes. */
export interface Fichier {
  contenu: Blob
  entetes: Headers
}

/** POST qui renvoie un fichier au lieu de JSON ; les erreurs restent en JSON. */
export async function postFichier(url: string, corps: unknown, accept = 'application/pdf'): Promise<Fichier> {
  const reponse = await envoyer('POST', url, corps ?? {}, `${accept}, application/problem+json`)
  return { contenu: await reponse.blob(), entetes: reponse.headers }
}

/** Raccourcis d'appel de l'API, un par méthode HTTP. */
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
