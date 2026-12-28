import { useDonnees } from './outils.ts'
import Dialogue from './Dialogue.tsx'
import { FichiersJoints } from '../vehicules/FichiersJoints.tsx'
import type { FichierJoint } from '../vehicules/types.ts'

/** Factures d'un achat ou d'une réparation : les voir et, pour le gestionnaire, en ajouter. `url` : adresse de leur liste. */
export function Factures({ url, gerer, onChange }: { url: string; gerer: boolean; onChange?: () => void }) {
  const { donnees, erreur, recharger } = useDonnees<FichierJoint[]>(url)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p className="chargement">Chargement…</p>
  return (
    <>
      <FichiersJoints
        url={url}
        fichiers={donnees}
        vide="Aucune facture jointe."
        ajouter={gerer ? 'Ajouter la facture' : undefined}
        retirer={gerer}
        onChange={() => {
          recharger()
          onChange?.()
        }}
      />
      {gerer && <p className="aide">Une facture ne se retire que le jour où elle est ajoutée. Ensuite, elle est gardée.</p>}
    </>
  )
}

/** Fenêtre des factures ; `resume` rappelle l'achat concerné. */
export function DialogueFactures({
  titre,
  resume,
  onFermer,
  ...factures
}: {
  titre: string
  resume?: string
  url: string
  gerer: boolean
  onFermer: () => void
  onChange?: () => void
}) {
  return (
    <Dialogue titre={titre} onFermer={onFermer}>
      {resume && <p>{resume}</p>}
      <Factures {...factures} />
    </Dialogue>
  )
}

/** Cellule « Facture » d'une liste : dit si elle manque et ouvre la fenêtre pour la voir ou la joindre. */
export function EtatFacture({
  nombre,
  gerer,
  attendue = true,
  onOuvrir,
}: {
  nombre: number
  gerer: boolean
  /** Faux quand il n'y a rien eu à payer : on peut joindre une facture, mais elle ne manque pas. */
  attendue?: boolean
  onOuvrir: () => void
}) {
  return (
    <>
      {nombre === 0 && attendue && <span className="pastille pastille-ambre">Manque</span>}{' '}
      {(gerer || nombre > 0) && (
        <button type="button" className="lien" onClick={onOuvrir}>
          {nombre === 0 ? 'Joindre la facture' : nombre === 1 ? 'Voir la facture' : `Voir les ${nombre} factures`}
        </button>
      )}
    </>
  )
}
