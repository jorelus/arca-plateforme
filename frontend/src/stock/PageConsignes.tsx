import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import MagasinCourant from './MagasinCourant.tsx'
import type { ConsigneVue, MagasinVue, PageVue, RetourConsigneVue } from './types.ts'

/**
 * Gallons consignés (D-47, STK-08, RG-28) : ce que l'ARCA détient encore, les vides à rendre au
 * fournisseur et les retours déjà faits.
 */
export default function PageConsignes() {
  return <MagasinCourant>{(m) => <Consignes magasin={m} />}</MagasinCourant>
}

/** Montant à deux décimales, ou un tiret si inconnu. */
const montant = (v: number | null) =>
  v == null ? '—' : v.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Contenants consignés du magasin et retours déjà faits. */
function Consignes({ magasin }: { magasin: MagasinVue }) {
  const { aPermission } = useAuth()
  const gere = aPermission('STOCK_GERER')
  const etat = useDonnees<ConsigneVue[]>(`/api/stock/magasins/${magasin.id}/consignes`)
  const retours = useDonnees<PageVue<RetourConsigneVue>>(`/api/stock/magasins/${magasin.id}/consignes/retours`)
  const [retour, setRetour] = useState<ConsigneVue | null>(null)

  return (
    <section>
      <div className="titre-page">
        <h1>Gallons consignés — {magasin.libelle}</h1>
      </div>
      <p className="aide">
        Un gallon consigné reste suivi jusqu'au retour du vide au fournisseur. Vides à rendre = contenants détenus moins
        les pleins encore en stock.
      </p>
      {etat.erreur && <p className="alerte alerte-erreur">{etat.erreur}</p>}
      {etat.donnees && etat.donnees.length === 0 && (
        <p className="discret">Aucun article consigné. Cochez « Contenant consigné » sur l'article, dans le catalogue.</p>
      )}
      {etat.donnees && etat.donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Article</th>
              <th>Reçus</th>
              <th>Rendus</th>
              <th>Détenus</th>
              <th>Pleins en stock</th>
              <th>Vides à rendre</th>
              <th>Consigne détenue</th>
              {gere && <th />}
            </tr>
          </thead>
          <tbody>
            {etat.donnees.map((c) => (
              <tr key={c.articleId}>
                <td>
                  {c.libelle} <span className="discret">{c.code}</span>
                </td>
                <td>{c.recus}</td>
                <td>{c.rendus}</td>
                <td>{c.detenus}</td>
                <td>{c.pleinsEnStock}</td>
                <td>{c.videsARendre > 0 ? <strong>{c.videsARendre}</strong> : 0}</td>
                <td>{montant(c.consigneDetenue)}</td>
                {gere && (
                  <td>
                    {c.videsARendre > 0 && (
                      <button className="lien" onClick={() => setRetour(c)}>Rendre des vides</button>
                    )}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <h2>Retours au fournisseur</h2>
      {retours.donnees && retours.donnees.elements.length === 0 && <p className="discret">Aucun retour enregistré.</p>}
      {retours.donnees && retours.donnees.elements.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Article</th>
              <th>Vides rendus</th>
              <th>Fournisseur</th>
              <th>Référence</th>
            </tr>
          </thead>
          <tbody>
            {retours.donnees.elements.map((r) => (
              <tr key={r.id}>
                <td>{dateFr(r.dateRetour)}</td>
                <td>{r.articleLibelle}</td>
                <td>{r.quantite} {r.unite}</td>
                <td>{r.fournisseur}</td>
                <td>{r.reference ?? '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {retour && (
        <RetourVides
          magasin={magasin}
          consigne={retour}
          onFermer={() => setRetour(null)}
          onEnregistre={() => {
            setRetour(null)
            etat.recharger()
            retours.recharger()
          }}
        />
      )}
    </section>
  )
}

/** Retour de contenants vides au fournisseur. */
function RetourVides({
  magasin,
  consigne,
  onFermer,
  onEnregistre,
}: {
  magasin: MagasinVue
  consigne: ConsigneVue
  onFermer: () => void
  onEnregistre: () => void
}) {
  const [quantite, setQuantite] = useState(String(consigne.videsARendre))
  const [fournisseur, setFournisseur] = useState('')
  const [reference, setReference] = useState('')
  const [dateRetour, setDateRetour] = useState(aujourdhuiIso())
  const [erreur, setErreur] = useState<string | null>(null)
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      await api.post(`/api/stock/magasins/${magasin.id}/consignes/retours`, {
        articleId: consigne.articleId,
        quantite: Number(quantite),
        fournisseur,
        reference,
        dateRetour,
      })
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={`Rendre des vides : ${consigne.libelle}`} onFermer={onFermer}>
      <form onSubmit={soumettre}>
        <div className="grille-2">
          <label>
            Vides rendus ({consigne.videsARendre} au plus)
            <input
              type="number"
              min={1}
              max={consigne.videsARendre}
              value={quantite}
              onChange={(e) => setQuantite(e.target.value)}
              required
            />
          </label>
          <label>
            Date du retour
            <input type="date" value={dateRetour} max={aujourdhuiIso()} onChange={(e) => setDateRetour(e.target.value)} required />
          </label>
        </div>
        <label>
          Fournisseur
          <input value={fournisseur} onChange={(e) => setFournisseur(e.target.value)} required />
        </label>
        <label>
          Référence (bon de retour)
          <input value={reference} onChange={(e) => setReference(e.target.value)} />
        </label>
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer le retour</button>
        </div>
      </form>
    </Dialogue>
  )
}
