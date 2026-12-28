import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { correspond } from '../composants/recherche.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { BonsGeneratrices, BonsVehicules } from './Bons.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import ChampsBons from './ChampsBons.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { enCoupures, enNumeros, enSaisie, htg, moisFr, montantBons, texte } from './formats.ts'
import { BonsDotes, DetailSolde } from './PageMesBons.tsx'
import ReserveCarburant from './ReserveCarburant.tsx'
import { remiseDotation } from './remises.ts'
import { DialogueSignature, EtatSignature } from './SignatureBons.tsx'
import StockBons, { NumerosDeBons } from './StockBons.tsx'
import { useStockDisponible } from './stock.ts'
import type { Dotation } from './types.ts'

/** Onglets de la page. */
const ONGLETS = [
  { cle: 'fiches', libelle: 'Distribution des bons' },
  { cle: 'vehicules', libelle: 'Carburant des véhicules' },
  { cle: 'bons', libelle: 'Bons des génératrices' },
  { cle: 'stock', libelle: 'Stock de bons' },
  { cle: 'reserve', libelle: 'Réserve de carburant' },
]

/** Carburant : bons dotés aux entités et aux personnes, bons des véhicules et des génératrices, stock de bons et réserve. */
export default function PageCarburant() {
  const [params, setParams] = useSearchParams()
  const onglet = ONGLETS.find((o) => o.cle === params.get('onglet'))?.cle ?? 'fiches'
  return (
    <section>
      <h1>Bons et carburant</h1>
      <div className="barre-actions" role="tablist">
        {ONGLETS.map((o) => (
          <button
            key={o.cle}
            role="tab"
            aria-selected={o.cle === onglet}
            className={o.cle === onglet ? '' : 'secondaire'}
            onClick={() => setParams({ onglet: o.cle })}
          >
            {o.libelle}
          </button>
        ))}
      </div>
      {onglet === 'fiches' && <Dotations />}
      {onglet === 'vehicules' && <BonsVehicules />}
      {onglet === 'bons' && <BonsGeneratrices />}
      {onglet === 'stock' && <StockBons />}
      {onglet === 'reserve' && <ReserveCarburant />}
    </section>
  )
}

/** Dotations du mois : qui reçoit des bons et combien. */
function Dotations() {
  const { gerer } = useAccesVehicules()
  const [mois, setMois] = useState(aujourdhuiIso().slice(0, 7))
  const { donnees, erreur, recharger } = useDonnees<Dotation[]>(`/api/vehicules/dotations?mois=${mois}`)
  const [fenetre, setFenetre] = useState<{ dotation?: Dotation; supprimer?: boolean; signer?: boolean } | null>(null)
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  const [recherche, setRecherche] = useState('')
  const visibles = donnees?.filter((d) => correspond(recherche, d.beneficiaire)) ?? []
  // Des bons qui viennent d'être remis se font signer tout de suite, tant que la personne est là.
  const fait = (aSigner?: Dotation) => {
    setFenetre(aSigner ? { dotation: aSigner, signer: true } : null)
    recharger()
  }
  // Reprend les dotations du mois précédent.
  const reconduire = async () => {
    setMessage(null)
    try {
      const { nombre: n } = await api.post<{ nombre: number }>('/api/vehicules/dotations/reconduction', { mois })
      setMessage({ texte: n === 0 ? 'Toutes les dotations du mois précédent sont déjà reprises.' : `${n} dotation(s) reprise(s).`, erreur: false })
      recharger()
    } catch (ex) {
      setMessage({ texte: messageErreur(ex), erreur: true })
    }
  }
  return (
    <>
      <div className="titre-page">
        <div className="filtres">
          <Champ libelle="Mois" type="month" required valeur={mois} onChange={(m) => m && setMois(m)} />
          <label>
            Rechercher un bénéficiaire
            <input type="search" placeholder="Agent, direction ou service" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
          </label>
        </div>
        {gerer && (
          <div className="barre-actions">
            <button className="secondaire" onClick={reconduire}>
              Reprendre le mois précédent
            </button>
            <button onClick={() => setFenetre({})}>Distribuer des bons</button>
          </div>
        )}
      </div>
      {message && <p className={`alerte ${message.erreur ? 'alerte-erreur' : 'alerte-info'}`}>{message.texte}</p>}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun bon doté en {moisFr(mois)}.</strong>
        </div>
      )}
      {donnees && donnees.length > 0 && visibles.length === 0 && <p className="discret">Aucun bon pour « {recherche.trim()} ».</p>}
      {visibles.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Bénéficiaire</th>
              <th>Bons</th>
              <th>Reste aujourd'hui</th>
              <th>Remis le</th>
              <th>Reçus par</th>
              <th>Observations</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {visibles.map((d) => (
              <tr key={d.id}>
                <td>
                  {d.beneficiaire}
                  {d.agentId != null && <div className="discret">Bons personnels</div>}
                  {d.membreConseil && <div className="discret">Conseil d'administration</div>}
                </td>
                <td>
                  <BonsDotes dotation={d} />
                  <NumerosDeBons plages={d.numeros} />
                </td>
                <td>{d.solde && <DetailSolde solde={d.solde} />}</td>
                <td>{d.dateRemise ? dateFr(d.dateRemise) : <span className="pastille pastille-ambre">À remettre</span>}</td>
                <td>
                  {d.recuPar}
                  <EtatSignature remise={remiseDotation(d)} remettre={gerer} onFait={recharger} />
                </td>
                <td>{d.observations}</td>
                {gerer && (
                  <td>
                    {!d.signee && (
                      <>
                        <button className="lien" onClick={() => setFenetre({ dotation: d })}>
                          Modifier
                        </button>
                        <button className="lien" onClick={() => setFenetre({ dotation: d, supprimer: true })}>
                          Supprimer
                        </button>
                      </>
                    )}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">Total</th>
              <th colSpan={gerer ? 6 : 5}>
                {htg(visibles.reduce((s, d) => s + montantBons(d.coupures), 0))}
                <div className="discret">{visibles.reduce((s, d) => s + d.nombreBons, 0)} bons</div>
              </th>
            </tr>
          </tfoot>
        </table>
      )}
      {fenetre?.signer && fenetre.dotation && (
        <DialogueSignature remise={remiseDotation(fenetre.dotation)} onFermer={() => setFenetre(null)} onFait={() => fait()} />
      )}
      {fenetre && !fenetre.supprimer && !fenetre.signer && (
        <DialogueDotation mois={mois} dotation={fenetre.dotation} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre?.supprimer && fenetre.dotation && (
        <DialogueConfirmation
          titre="Confirmer la suppression"
          message={`Supprimer la dotation de ${fenetre.dotation.beneficiaire} pour ${moisFr(mois)} ?`}
          bouton="Supprimer"
          url={`/api/vehicules/dotations/${fenetre.dotation.id}`}
          suppression
          onFermer={() => setFenetre(null)}
          onFait={() => fait()}
        />
      )}
    </>
  )
}

type Genre = 'ENTITE' | 'AGENT' | 'CONSEIL'
const GENRES: Record<Genre, string> = {
  ENTITE: 'Une direction ou un service',
  AGENT: 'Un agent (DG, directeur, chef de service…)',
  CONSEIL: "Un membre du Conseil d'administration",
}

/** Création ou correction d'une dotation. */
function DialogueDotation({ mois, dotation: d, onFermer, onFait }: { mois: string; dotation?: Dotation; onFermer: () => void; onFait: (aSigner?: Dotation) => void }) {
  const { donnees: entites } = useDonnees<EntiteVue[]>(d ? null : '/api/organigramme')
  const [genre, setGenre] = useState<Genre>('ENTITE')
  const [directionId, setDirectionId] = useState<number | null>(null)
  const [agentId, setAgentId] = useState<number | null>(null)
  const [membre, setMembre] = useState('')
  const [nombres, setNombres] = useState(() => enSaisie(d?.coupures))
  const [numeros, setNumeros] = useState<Record<string, string>>({})
  const [dateRemise, setDateRemise] = useState(d ? (d.dateRemise ?? '') : aujourdhuiIso())
  const stock = useStockDisponible(d?.dateRemise ? d.coupures : undefined)
  const [observations, setObservations] = useState(d?.observations ?? '')
  return (
    <FormulaireDialogue
      titre={d ? `Dotation de ${d.beneficiaire}` : 'Distribuer des bons'}
      icone="carburant"
      teinte="ambre"
      intro={`Bons de carburant pour ${moisFr(mois)}. Sans date de remise, ils sont seulement prévus et ne sortent pas du stock. La personne qui les reçoit signe à l'étape suivante.`}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          mois,
          directionId: genre === 'ENTITE' ? directionId : null,
          agentId: genre === 'AGENT' ? agentId : null,
          membreConseil: genre === 'CONSEIL' ? texte(membre) : null,
          coupures: enCoupures(nombres),
          numeros: enNumeros(numeros),
          dateRemise: texte(dateRemise),
          observations: texte(observations),
          version: d?.version,
        }
        const remise = await (d ? api.put<Dotation>(`/api/vehicules/dotations/${d.id}`, corps) : api.post<Dotation>('/api/vehicules/dotations', corps))
        onFait(remise?.aSigner && !d?.dateRemise ? remise : undefined)
      }}
    >
      {!d && <Choix libelle="Bénéficiaire" valeur={genre} onChange={setGenre} libelles={GENRES} />}
      {!d && genre === 'ENTITE' && (
        <ChoixEntite
          libelle="Direction ou service"
          // Le Conseil d'administration ne gère pas de véhicules (D-55) : ses membres sont dotés un par un.
          entites={(entites ?? []).filter((e) => e.type !== 'CONSEIL_ADMINISTRATION')}
          valeur={directionId}
          onChange={setDirectionId}
        />
      )}
      {!d && genre === 'AGENT' && <ChoixAgent libelle="Agent" valeur={agentId} onChange={setAgentId} requis />}
      {!d && genre === 'CONSEIL' && <Champ libelle="Nom du membre" required maxLength={150} valeur={membre} onChange={setMembre} />}
      <ChampsBons
        legende="Bons dotés"
        nombres={nombres}
        onChange={setNombres}
        // Tant que les bons ne sont pas remis, la dotation ne prend rien au stock.
        stock={dateRemise ? stock : undefined}
        numeros={numeros}
        onNumeros={dateRemise && stock ? setNumeros : undefined}
      />
      <Champ libelle="Remis le" type="date" max={aujourdhuiIso()} valeur={dateRemise} onChange={setDateRemise} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}
