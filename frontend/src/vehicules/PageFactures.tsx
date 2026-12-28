import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ } from './Champs.tsx'
import { FichiersJoints } from './FichiersJoints.tsx'
import { htg } from './formats.ts'
import { LIBELLES_ACHAT, type Achat, type LigneVehicule } from './types.ts'

/** Deux natures peuvent avoir le même numéro. */
const cleDe = (a: Achat) => `${a.nature}-${a.objetId}`

/** Factures de tous les achats et réparations du parc, et ceux dont la facture manque. Sur douze mois par défaut. */
export default function PageFactures() {
  const { gerer } = useAccesVehicules()
  const [params, setParams] = useSearchParams()
  const jour = aujourdhuiIso()
  const du = params.get('du') ?? `${Number(jour.slice(0, 4)) - 1}${jour.slice(4)}`
  const au = params.get('au') ?? jour
  const nature = params.get('nature') ?? ''
  const vehicule = params.get('vehicule') ?? ''
  const manquantes = params.get('etat') === 'manquantes'
  // Achat dont la fenêtre des factures est ouverte ; relu dans la liste après chaque ajout.
  const [ouvert, setOuvert] = useState<string | null>(null)
  const { donnees: vehicules } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const { donnees, erreur, recharger } = useDonnees<Achat[]>(
    du && au ? `/api/vehicules/factures?du=${du}&au=${au}${vehicule && `&vehiculeId=${vehicule}`}` : null,
  )
  // Les filtres vivent dans l'adresse : un lien peut ouvrir la page déjà filtrée.
  const changer = (cle: string, valeur: string) =>
    setParams(
      (p) => {
        if (valeur) p.set(cle, valeur)
        else p.delete(cle)
        return p
      },
      { replace: true },
    )
  const deNature = donnees?.filter((a) => !nature || a.nature === nature) ?? []
  const sansFacture = deNature.filter((a) => a.factures.length === 0).length
  const achats = manquantes ? deNature.filter((a) => a.factures.length === 0) : deNature
  const choisi = donnees?.find((a) => cleDe(a) === ouvert)
  return (
    <section>
      <h1>Factures</h1>
      <p className="aide">
        Achats et réparations du parc. Les bons donnés pour un véhicule n'ont pas de facture à eux : c'est celle de l'achat du paquet de bons.
        Un plein payé directement à la station a la sienne.
      </p>
      <div className="filtres">
        <Champ libelle="Du" type="date" max={au} valeur={du} onChange={(v) => changer('du', v)} />
        <Champ libelle="Au" type="date" min={du} valeur={au} onChange={(v) => changer('au', v)} />
        <label>
          Achat
          <select value={nature} onChange={(e) => changer('nature', e.target.value)}>
            <option value="">Tous</option>
            {Object.entries(LIBELLES_ACHAT).map(([cle, libelle]) => (
              <option key={cle} value={cle}>
                {libelle}
              </option>
            ))}
          </select>
        </label>
        <label>
          Véhicule
          <select value={vehicule} onChange={(e) => changer('vehicule', e.target.value)}>
            <option value="">Tous</option>
            {vehicules?.map((v) => (
              <option key={v.id} value={v.id}>
                {v.libelle}
              </option>
            ))}
          </select>
        </label>
        <label className="case">
          <input type="checkbox" checked={manquantes} onChange={(e) => changer('etat', e.target.checked ? 'manquantes' : '')} />
          Sans facture seulement
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && (
        <p role="status">
          {deNature.length} {deNature.length > 1 ? 'achats' : 'achat'}, dont <strong>{sansFacture} sans facture</strong>.
        </p>
      )}
      {donnees && achats.length === 0 && (
        <div className="etat-vide">
          <strong>{manquantes && deNature.length > 0 ? 'Aucune facture ne manque.' : 'Aucun achat sur cette période.'}</strong>
        </div>
      )}
      {achats.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Achat</th>
              <th>Pour</th>
              <th>Fournisseur</th>
              <th className="nombre">Montant</th>
              <th>Facture</th>
            </tr>
          </thead>
          <tbody>
            {achats.map((a) => (
              <tr key={cleDe(a)}>
                <td>{dateFr(a.date)}</td>
                <td>
                  {a.objet}
                  {a.numero && <div className="discret">N° {a.numero}</div>}
                </td>
                <td>{a.vehiculeId ? <Link to={`/vehicules/parc/${a.vehiculeId}`}>{a.pour}</Link> : a.pour}</td>
                <td>{a.fournisseur}</td>
                <td className="nombre">{a.montant == null ? <span className="discret">Non saisi</span> : htg(a.montant)}</td>
                <td>
                  {a.factures.length === 0 && <span className="pastille pastille-ambre">Manque</span>}{' '}
                  {(gerer || a.factures.length > 0) && (
                    <button className="lien" onClick={() => setOuvert(cleDe(a))}>
                      {a.factures.length === 0 ? 'Joindre' : a.factures.length === 1 ? 'Voir la facture' : `Voir les ${a.factures.length} fichiers`}
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row" colSpan={4}>
                Total
              </th>
              <th className="nombre">{htg(Math.round(achats.reduce((s, a) => s + (a.montant ?? 0), 0) * 100) / 100)}</th>
              <th />
            </tr>
          </tfoot>
        </table>
      )}
      {choisi && <DialogueFactures achat={choisi} gerer={gerer} onFermer={() => setOuvert(null)} onChange={recharger} />}
    </section>
  )
}

/** Factures d'un achat : les voir, en ajouter. Celles d'une réparation passent par l'adresse de sa demande. */
function DialogueFactures({ achat: a, gerer, onFermer, onChange }: { achat: Achat; gerer: boolean; onFermer: () => void; onChange: () => void }) {
  const reparation = a.nature === 'REPARATION'
  const url = reparation ? `/api/vehicules/reparations/${a.objetId}/fichiers` : `/api/vehicules/factures/${a.nature}/${a.objetId}`
  return (
    <Dialogue titre={`Facture : ${a.objet}`} onFermer={onFermer}>
      <p>
        {[dateFr(a.date), a.pour, a.fournisseur, a.montant != null && htg(a.montant)].filter(Boolean).join(' · ')}
        {reparation && (
          <>
            {' · '}
            <Link to={`/vehicules/reparations/${a.objetId}`}>Demande de réparation n° {a.objetId}</Link>
          </>
        )}
      </p>
      <FichiersJoints
        url={url}
        urlAjout={reparation ? `${url}?categorie=FACTURE` : url}
        fichiers={a.factures}
        vide="Aucune facture jointe."
        ajouter={gerer ? 'Ajouter la facture' : undefined}
        retirer={gerer}
        onChange={onChange}
      />
      {gerer && <p className="aide">Une facture ne se retire que le jour où elle est ajoutée. Ensuite, elle est gardée.</p>}
    </Dialogue>
  )
}
