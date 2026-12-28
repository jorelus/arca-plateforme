import { useState } from 'react'
import { envoyerFichiers } from '../vehicules/envoiFichiers.ts'
import { ChoixFichiers } from '../vehicules/FichiersJoints.tsx'

/**
 * Facture choisie en même temps que l'achat. Si elle ne passe pas, un nouvel envoi reprend l'achat déjà
 * enregistré au lieu d'en créer un second.
 */
export function useEnvoiFactures<T>(adresse: (achat: T) => string) {
  const [factures, setFactures] = useState<File[]>([])
  // Achat enregistré dont la facture n'est pas encore passée, et fichiers déjà reçus par le serveur.
  const [enAttente, setEnAttente] = useState<{ achat: T; envoyes: Set<File> } | null>(null)
  const champ = <ChoixFichiers libelle="Facture, scan ou photo" onChange={setFactures} />
  return {
    champ,
    /** L'achat déjà enregistré, tant que sa facture reste à envoyer. */
    achat: enAttente?.achat ?? null,
    /** Ce qui remplace le formulaire quand il ne reste que la facture à envoyer. */
    reste: enAttente && (
      <>
        <p className="alerte alerte-info">
          L'enregistrement est fait. Il reste à envoyer la facture ; vous pourrez aussi la joindre plus tard.
        </p>
        {champ}
      </>
    ),
    /** Enregistre l'achat une seule fois, envoie ses factures, puis rend l'achat. */
    envoyer: async (enregistrer: () => Promise<T>): Promise<T> => {
      const courant = enAttente ?? { achat: await enregistrer(), envoyes: new Set<File>() }
      if (factures.length > 0) {
        setEnAttente(courant)
        await envoyerFichiers(adresse(courant.achat), factures, courant.envoyes)
      }
      return courant.achat
    },
  }
}
