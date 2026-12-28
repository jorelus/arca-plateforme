import { useState } from 'react'
import { envoyerFichiers } from './envoiFichiers.ts'
import { ChoixFichiers } from './FichiersJoints.tsx'
import type { NatureAchat } from './types.ts'

/** Facture choisie en même temps que l'achat. Si elle ne passe pas, un nouvel envoi reprend l'achat déjà enregistré. */
export function useFacture(nature: NatureAchat) {
  const [factures, setFactures] = useState<File[]>([])
  // Achat déjà enregistré dont la facture n'est pas encore passée, et fichiers déjà reçus par le serveur.
  const [achat, setAchat] = useState<{ id: number; envoyes: Set<File> } | null>(null)
  const champ = <ChoixFichiers libelle="Facture, scan ou photo" onChange={setFactures} />
  return {
    champ,
    /** Ce qui remplace le formulaire quand il ne reste que la facture à envoyer. */
    reste: achat && (
      <>
        <p className="alerte alerte-info">
          L'achat est enregistré. Il reste à envoyer la facture ; vous pourrez aussi le faire dans la page Factures.
        </p>
        {champ}
      </>
    ),
    /** Enregistre l'achat une seule fois, puis envoie ses factures. `enregistrer` rend l'achat créé. */
    envoyer: async (enregistrer: () => Promise<{ id: number }>) => {
      let a = achat
      if (!a) {
        a = { id: (await enregistrer()).id, envoyes: new Set() }
        if (factures.length > 0) setAchat(a)
      }
      await envoyerFichiers(`/api/vehicules/factures/${nature}/${a.id}`, factures, a.envoyes)
    },
  }
}
