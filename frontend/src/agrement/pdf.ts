import { postFichier } from '../api/client.ts'

/**
 * Demande un PDF au serveur (génération ou réimpression d'un certificat) et l'ouvre dans un nouvel
 * onglet, prêt à imprimer. L'onglet est ouvert avant l'appel pour ne pas être bloqué par le navigateur.
 */
export async function ouvrirPdf(url: string, corps: unknown): Promise<{ id: number; numero: string }> {
  const onglet = window.open('', '_blank')
  try {
    const { contenu, entetes } = await postFichier(url, corps)
    const lien = URL.createObjectURL(contenu)
    if (onglet) {
      onglet.location.href = lien
    } else {
      const a = document.createElement('a')
      a.href = lien
      a.download = `certificat-${entetes.get('X-Certificat-Numero') ?? ''}.pdf`
      a.click()
    }
    setTimeout(() => URL.revokeObjectURL(lien), 60_000)
    return { id: Number(entetes.get('X-Certificat-Id')), numero: entetes.get('X-Certificat-Numero') ?? '' }
  } catch (e) {
    onglet?.close()
    throw e
  }
}
