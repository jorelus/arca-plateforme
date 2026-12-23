import { api } from '../api/client.ts'
import { allegerImage } from '../composants/outilsPhoto.ts'

export const TYPES_FICHIERS = 'image/jpeg,image/png,application/pdf'

/** Envoie les fichiers un par un ; `envoyes` retient ceux qui sont passés, pour reprendre après une erreur. */
export async function envoyerFichiers(url: string, fichiers: File[], envoyes = new Set<File>()) {
  for (const f of fichiers) {
    if (envoyes.has(f)) continue
    await api.televerser(url, await allegerImage(f))
    envoyes.add(f)
  }
}
