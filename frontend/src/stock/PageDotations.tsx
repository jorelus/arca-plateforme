import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ReceptionObjet from '../composants/ReceptionObjet.tsx'
import { useReceptions } from '../composants/receptions.ts'
import MagasinCourant from './MagasinCourant.tsx'
import {
  LIBELLES_PERIODICITE,
  type ArticleVue,
  type BeneficiaireVue,
  type BilanDotation,
  type DotationVue,
  type MagasinVue,
  type PageVue,
  type Periodicite,
} from './types.ts'

/**
 * Dotations régulières (D-50) : l'eau, par exemple, est remise à chaque service selon une quantité
 * fixée par semaine ou par mois, sans demande ni validation. Les besoins en plus passent par une
 * demande de fournitures.
 */
export default function PageDotations() {
  return <MagasinCourant>{(m) => <Dotations magasin={m} />}</MagasinCourant>
}

/** Dotations régulières du magasin et leur remise pour la période en cours. */
function Dotations({ magasin }: { magasin: MagasinVue }) {
  const { aPermission } = useAuth()
  const gere = aPermission('STOCK_GERER')
  const { donnees, erreur, recharger } = useDonnees<DotationVue[]>(`/api/stock/magasins/${magasin.id}/dotations`)
  const receptions = useReceptions('distributions', donnees?.map((d) => d.distributionId))
  // Remise qui vient d'être enregistrée : la personne est là, on la fait signer tout de suite.
  const [aFaireSigner, setAFaireSigner] = useState<number | null>(null)
  const [edition, setEdition] = useState<DotationVue | 'nouvelle' | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)

  // Exécute une action, affiche son résultat et recharge la liste.
  const agir = async (action: () => Promise<string>) => {
    setMessage(null)
    setEchec(null)
    try {
      setMessage(await action())
      recharger()
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  // Remet une seule dotation.
  const distribuer = (d: DotationVue) =>
    agir(async () => {
      const remise = await api.post<DotationVue>(`/api/stock/dotations/${d.id}/distribution`)
      setAFaireSigner(remise.distributionId)
      return `Dotation de « ${d.direction} » remise pour ${d.periode}.`
    })

  // Remet toutes les dotations qui restent, et signale celles que le stock ne couvre pas.
  const distribuerTout = () =>
    agir(async () => {
      const bilan = await api.post<BilanDotation[]>(`/api/stock/magasins/${magasin.id}/dotations/distribution`)
      const remises = bilan.filter((b) => b.resultat === 'DISTRIBUEE').length
      const manques = bilan.filter((b) => b.resultat === 'STOCK_INSUFFISANT')
      return (
        `${remises} dotation(s) remise(s).` +
        (manques.length > 0
          ? ` Stock insuffisant pour : ${manques.map((b) => `${b.article} (${b.direction})`).join(', ')}.`
          : '')
      )
    })

  const aRemettre = donnees?.filter((d) => d.actif && d.quantiteRemise == null).length ?? 0

  return (
    <section>
      <div className="titre-page">
        <h1>Dotations — {magasin.libelle}</h1>
        {gere && (
          <div className="actions">
            {aRemettre > 0 && <button onClick={distribuerTout}>Remettre les dotations de la période ({aRemettre})</button>}
            <button className="secondaire" onClick={() => setEdition('nouvelle')}>Nouvelle dotation</button>
          </div>
        )}
      </div>
      <p className="aide">
        Remises sans validation, une fois par semaine ou par mois. Un besoin en plus passe par une demande de fournitures.
      </p>
      {message && <p className="alerte alerte-info" role="status">{message}</p>}
      {(echec || erreur) && <p className="alerte alerte-erreur" role="alert">{echec ?? erreur}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucune dotation.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Bénéficiaire</th>
              <th>Article</th>
              <th>Quantité</th>
              <th>Période en cours</th>
              {gere && <th />}
            </tr>
          </thead>
          <tbody>
            {donnees.map((d) => (
              <tr key={d.id} className={d.actif ? '' : 'retiree'}>
                <td>{d.direction}</td>
                <td>
                  {d.articleLibelle} <span className="discret">{d.articleCode}</span>
                </td>
                <td>
                  {d.quantite} {d.unite}, {LIBELLES_PERIODICITE[d.periodicite].toLowerCase()}
                </td>
                <td>
                  {!d.actif
                    ? 'Suspendue'
                    : d.quantiteRemise != null
                      ? `${d.periode} : ${d.quantiteRemise} remis`
                      : `${d.periode} : à remettre (${d.enStock} en stock)`}
                  <ReceptionObjet objet="distributions" etat={receptions.etat(d.distributionId)} ouvrir={d.distributionId === aFaireSigner} onFait={receptions.recharger} />
                </td>
                {gere && (
                  <td>
                    {d.actif && d.quantiteRemise == null && (
                      <button className="lien" onClick={() => distribuer(d)}>Remettre</button>
                    )}{' '}
                    <button className="lien" onClick={() => setEdition(d)}>Modifier</button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {edition && (
        <EditionDotation
          magasin={magasin}
          dotation={edition === 'nouvelle' ? null : edition}
          onFermer={() => setEdition(null)}
          onEnregistre={() => {
            setEdition(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Création ou modification d'une dotation ; l'entité et l'article ne changent plus ensuite. */
function EditionDotation({
  magasin,
  dotation,
  onFermer,
  onEnregistre,
}: {
  magasin: MagasinVue
  dotation: DotationVue | null
  onFermer: () => void
  onEnregistre: () => void
}) {
  const { donnees: beneficiaires } = useDonnees<BeneficiaireVue[]>(dotation ? null : '/api/stock/beneficiaires')
  const { donnees: articles } = useDonnees<PageVue<ArticleVue>>(
    dotation ? null : '/api/stock/articles?actif=true&taille=200',
  )
  const [directionId, setDirectionId] = useState('')
  const [articleId, setArticleId] = useState('')
  const [quantite, setQuantite] = useState(String(dotation?.quantite ?? ''))
  const [periodicite, setPeriodicite] = useState<Periodicite>(dotation?.periodicite ?? 'MENSUELLE')
  const [actif, setActif] = useState(dotation?.actif ?? true)
  const [erreur, setErreur] = useState<string | null>(null)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      if (dotation) {
        await api.put(`/api/stock/dotations/${dotation.id}`, {
          quantite: Number(quantite),
          periodicite,
          actif,
          version: dotation.version,
        })
      } else {
        await api.post(`/api/stock/magasins/${magasin.id}/dotations`, {
          directionId: Number(directionId),
          articleId: Number(articleId),
          quantite: Number(quantite),
          periodicite,
        })
      }
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue
      titre={dotation ? `Dotation de « ${dotation.direction} » en ${dotation.articleLibelle}` : 'Nouvelle dotation'}
      onFermer={onFermer}
    >
      <form onSubmit={soumettre}>
        {!dotation && (
          <>
            <label>
              Bénéficiaire
              <select value={directionId} onChange={(e) => setDirectionId(e.target.value)} required>
                <option value="">Choisir…</option>
                {beneficiaires?.map((b) => (
                  <option key={b.id} value={b.id}>{b.libelle}</option>
                ))}
              </select>
            </label>
            <label>
              Article
              <select value={articleId} onChange={(e) => setArticleId(e.target.value)} required>
                <option value="">Choisir…</option>
                {articles?.elements.map((a) => (
                  <option key={a.id} value={a.id}>{a.libelle} ({a.unite})</option>
                ))}
              </select>
            </label>
          </>
        )}
        <div className="grille-2">
          <label>
            Quantité par période
            <input type="number" min={1} value={quantite} onChange={(e) => setQuantite(e.target.value)} required />
          </label>
          <label>
            Périodicité
            <select value={periodicite} onChange={(e) => setPeriodicite(e.target.value as Periodicite)}>
              <option value="HEBDOMADAIRE">{LIBELLES_PERIODICITE.HEBDOMADAIRE}</option>
              <option value="MENSUELLE">{LIBELLES_PERIODICITE.MENSUELLE}</option>
            </select>
          </label>
        </div>
        {dotation && (
          <label className="case">
            <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
            Dotation en vigueur
          </label>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}
