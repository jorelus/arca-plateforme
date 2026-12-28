import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useDonnees } from '../composants/outils.ts'
import { htg } from './formats.ts'
import type { CoutVehicule } from './types.ts'

/** Postes de dépense, dans l'ordre des colonnes. */
const COLONNES: [keyof CoutVehicule, string][] = [
  ['carburant', 'Carburant'],
  ['entretien', 'Entretien'],
  ['pieces', 'Pièces'],
  ['assurance', 'Assurance'],
  ['papiers', 'Autres papiers'],
  ['accidents', "Frais d'accident"],
]
/** Titres des colonnes, pour les autres tableaux de coûts. */
const TITRES_COUT = COLONNES.map(([, titre]) => titre)

/** Additionne les coûts, poste par poste. */
const additionner = (couts: CoutVehicule[]): CoutVehicule =>
  couts.reduce((s, c) => Object.fromEntries(Object.entries(s).map(([cle, n]) => [cle, n + c[cle as keyof CoutVehicule]])) as unknown as CoutVehicule, {
    carburant: 0,
    entretien: 0,
    pieces: 0,
    assurance: 0,
    papiers: 0,
    accidents: 0,
    total: 0,
    rembourse: 0,
  })

/** Cellules d'une ligne de coûts ; un poste à zéro reste vide. */
function Cellules({ cout: c }: { cout: CoutVehicule }) {
  return (
    <>
      {COLONNES.map(([cle]) => (
        <td key={cle} className="nombre">
          {c[cle] > 0 && htg(c[cle])}
        </td>
      ))}
      <td className="nombre">
        <strong>{htg(c.total)}</strong>
        {c.rembourse > 0 && <div className="discret">Remboursé : {htg(c.rembourse)}</div>}
      </td>
    </>
  )
}

/** Une ligne par véhicule ou par année, et le total. */
export function TableauCouts({
  titre,
  lignes,
  derniere,
}: {
  titre: string
  lignes: { cle: number; libelle: ReactNode; cout: CoutVehicule; fin?: string }[]
  /** Titre d'une colonne de plus, remplie par `fin`. */
  derniere?: string
}) {
  return (
    <table className="tableau tableau-rapport">
      <thead>
        <tr>
          <th>{titre}</th>
          {[...TITRES_COUT, 'Coût total', ...(derniere ? [derniere] : [])].map((t) => (
            <th key={t} className="nombre">
              {t}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {lignes.map((l) => (
          <tr key={l.cle}>
            <td>{l.libelle}</td>
            <Cellules cout={l.cout} />
            {derniere && <td className="nombre">{l.fin}</td>}
          </tr>
        ))}
      </tbody>
      {lignes.length > 1 && (
        <tfoot>
          <tr>
            <td>
              <strong>Total</strong>
            </td>
            <Cellules cout={additionner(lignes.map((l) => l.cout))} />
            {derniere && <td />}
          </tr>
        </tfoot>
      )}
    </table>
  )
}

/** Rappelle ce que les coûts comptent ou non. */
export const NoteCouts = () => (
  <p className="aide">
    La réparation d'un accident compte dans l'entretien. Le remboursement de l'assurance n'est pas déduit. Les pièces prises au Stock n'ont pas de
    prix ici.
  </p>
)

/** Onglet de la fiche : ce que le véhicule a coûté, année par année. */
export function CoutsDuVehicule({ vehiculeId }: { vehiculeId: number }) {
  const { donnees, erreur } = useDonnees<{ annee: number; cout: CoutVehicule }[]>(`/api/vehicules/parc/${vehiculeId}/couts`)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!donnees) return <p className="chargement">Chargement…</p>
  if (donnees.length === 0) return <p className="discret">Aucune dépense enregistrée.</p>
  return (
    <>
      <TableauCouts titre="Année" lignes={donnees.map((a) => ({ cle: a.annee, libelle: a.annee, cout: a.cout }))} />
      <NoteCouts />
      <p>
        <Link to={`/vehicules/factures?vehicule=${vehiculeId}`}>Factures de ce véhicule</Link>
      </p>
    </>
  )
}
