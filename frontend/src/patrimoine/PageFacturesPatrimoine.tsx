import { useState } from 'react'
import { Link } from 'react-router-dom'
import { DialogueFactures, EtatFacture } from '../composants/Factures.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { ADRESSES_FACTURE, LIBELLES_OBJET_FACTURE, type Achat } from './types.ts'

/** Montant en gourdes ; rien si le montant est inconnu. */
const montant = (n: number | null) => (n == null ? null : `${n.toLocaleString('fr-FR')}\u00a0HTG`)

/** Achats de biens et de licences, réparations, et leurs factures ; ceux dont la facture manque. */
export default function PageFacturesPatrimoine() {
  const [sansFacture, setSansFacture] = useState(false)
  const [page, setPage] = useState(0)
  const [ouvert, setOuvert] = useState<Achat | null>(null)
  const { donnees, erreur, recharger } = useDonnees<{ elements: Achat[]; total: number; page: number; pages: number }>(
    `/api/patrimoine/achats?sansFacture=${sansFacture}&page=${page}&taille=50`,
  )
  return (
    <section>
      <h1>Factures</h1>
      <p className="aide">
        Biens et licences achetés, réparations payées. Un bien sans date d'achat, valeur ni fournisseur n'attend pas de facture.
      </p>
      <div className="filtres">
        <label className="case">
          <input
            type="checkbox"
            checked={sansFacture}
            onChange={(e) => {
              setSansFacture(e.target.checked)
              setPage(0)
            }}
          />
          Sans facture seulement
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.total === 0 && (
        <div className="etat-vide">
          <strong>{sansFacture ? 'Aucune facture ne manque.' : 'Aucun achat enregistré.'}</strong>
        </div>
      )}
      {donnees && donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Achat</th>
              <th>Objet</th>
              <th>Fournisseur</th>
              <th className="nombre">Montant</th>
              <th>Facture</th>
            </tr>
          </thead>
          <tbody>
            {donnees.elements.map((a) => (
              <tr key={`${a.objet}-${a.id}`}>
                <td>{dateFr(a.date) || <span className="discret">Non saisie</span>}</td>
                <td>{LIBELLES_OBJET_FACTURE[a.objet]}</td>
                <td>
                  <Link to={a.bienId ? `/patrimoine/biens/${a.bienId}` : '/patrimoine/licences'}>
                    {[a.reference, a.libelle].filter(Boolean).join(' – ')}
                  </Link>
                </td>
                <td>{a.fournisseur}</td>
                <td className="nombre">{montant(a.montant) ?? <span className="discret">Non saisi</span>}</td>
                <td>
                  <EtatFacture nombre={a.factures} gerer={a.modifiable} onOuvrir={() => setOuvert(a)} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {donnees && donnees.pages > 1 && (
        <div className="pagination">
          <button disabled={page === 0} onClick={() => setPage(page - 1)}>
            Précédente
          </button>
          <span>
            Page {page + 1} sur {donnees.pages}
          </span>
          <button disabled={page + 1 >= donnees.pages} onClick={() => setPage(page + 1)}>
            Suivante
          </button>
        </div>
      )}
      {ouvert && (
        <DialogueFactures
          titre={`Facture : ${ouvert.libelle}`}
          resume={[dateFr(ouvert.date), ouvert.reference, ouvert.fournisseur, montant(ouvert.montant)].filter(Boolean).join(' · ')}
          url={`/api/patrimoine/${ADRESSES_FACTURE[ouvert.objet]}/${ouvert.id}/factures`}
          gerer={ouvert.modifiable}
          onFermer={() => {
            // Rechargée à la fermeture : la ligne complétée quitte alors la liste des factures manquantes.
            setOuvert(null)
            if (sansFacture) setPage(0)
            recharger()
          }}
        />
      )}
    </section>
  )
}
