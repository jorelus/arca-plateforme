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
