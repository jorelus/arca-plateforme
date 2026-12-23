/** Initiales affichées quand l'agent n'a pas de photo. */
export function initiales(prenom: string, nom: string): string {
  return `${prenom.trim().charAt(0)}${nom.trim().charAt(0)}`.toUpperCase()
}

/** Côté max de la photo envoyée, en pixels : assez pour l'organigramme, léger pour la base. */
const COTE_MAX = 400

/**
 * Réduit et recadre la photo choisie (carré, 400 px, JPEG) avant l'envoi : une photo de téléphone
 * de plusieurs Mo devient un fichier de quelques dizaines de Ko. Sans canvas (anciens navigateurs,
 * tests), le fichier part tel quel et le serveur applique sa limite de 1 Mo.
 */
export async function preparerPhoto(fichier: File): Promise<File> {
  if (typeof createImageBitmap !== 'function') return fichier
  try {
    const image = await createImageBitmap(fichier)
    const cote = Math.min(image.width, image.height)
    const sortie = Math.min(COTE_MAX, cote)
    const canvas = document.createElement('canvas')
    canvas.width = sortie
    canvas.height = sortie
    const ctx = canvas.getContext('2d')
    if (!ctx) return fichier
    ctx.drawImage(image, (image.width - cote) / 2, (image.height - cote) / 2, cote, cote, 0, 0, sortie, sortie)
    const blob = await new Promise<Blob | null>((ok) => canvas.toBlob(ok, 'image/jpeg', 0.85))
    return blob ? new File([blob], 'photo.jpg', { type: 'image/jpeg' }) : fichier
  } catch {
    return fichier
  }
}

const POIDS_LISIBLE = 2_000_000
const COTE_LISIBLE = 2600

/** Allège une photo de téléphone sans la recadrer : un papier reste lisible. Un PDF ou un fichier léger part tel quel. */
export async function allegerImage(fichier: File): Promise<File> {
  if (!fichier.type.startsWith('image/') || fichier.size <= POIDS_LISIBLE || typeof createImageBitmap !== 'function') return fichier
  try {
    const image = await createImageBitmap(fichier)
    const echelle = Math.min(1, COTE_LISIBLE / Math.max(image.width, image.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(image.width * echelle)
    canvas.height = Math.round(image.height * echelle)
    const ctx = canvas.getContext('2d')
    if (!ctx) return fichier
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height)
    const blob = await new Promise<Blob | null>((ok) => canvas.toBlob(ok, 'image/jpeg', 0.88))
    return blob && blob.size < fichier.size ? new File([blob], fichier.name.replace(/\.\w+$/, '') + '.jpg', { type: 'image/jpeg' }) : fichier
  } catch {
    return fichier
  }
}
