import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { useAccesVehicules } from './acces.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import ChampsBons from './ChampsBons.tsx'
import ChoixPersonne from './ChoixPersonne.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import DialogueRetourBon from './DialogueRetourBon.tsx'
import { detailBons, enCoupures, enNumeros, enSaisie, gallons, htg, km, nombre, retourAttendu, texte } from './formats.ts'
import { agentDe, nomDe, personne } from './personne.ts'
import { remiseBon } from './remises.ts'
import { DialogueSignature, EtatSignature } from './SignatureBons.tsx'
import { useStockDisponible } from './stock.ts'
import { NumerosDeBons } from './StockBons.tsx'
import { useFacture } from './useFacture.tsx'
import { CARBURANTS_POMPE, type CarburantPompe, LIBELLES_CARBURANT, type Bon, type FicheVehicule, type Generatrice, type LigneVehicule } from './types.ts'

/** Premier jour du mois en cours. */
const debutDuMois = () => `${aujourdhuiIso().slice(0, 7)}-01`
/** Arrondit à deux décimales. */
const arrondi = (n: number) => Math.round(n * 100) / 100
/** Comment le carburant est payé : bons remis par valeur, argent à la station, ou réserve. */
const detailPaiement = (b: Bon) => (b.deReserve ? 'Pris dans la réserve' : b.achatDirect ? 'Payé directement' : detailBons(b.coupures))
/** Vide quand aucun bon ne porte ses gallons : zéro serait faux. */
const totalGallons = (bons: Bon[]) => gallons(arrondi(bons.reduce((s, b) => s + (b.gallons ?? 0), 0)) || null)

/** Bons remis pour les véhicules : des bons de valeur fixe, dont le montant est le total. */
export function BonsVehicules() {
  const { gerer } = useAccesVehicules()
  const { donnees: parc } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const [vehiculeId, setVehiculeId] = useState('')
  const enService = parc?.filter((v) => v.statut !== 'REFORME') ?? []
  return (
    <>
      {parc && enService.length === 0 && (
        <p className="alerte alerte-info">
          Aucun véhicule dans le parc. <Link to="/vehicules/parc">Enregistrez d'abord le véhicule</Link>.
        </p>
      )}
      <ListeBons
        genre="vehicule"
        filtre={vehiculeId ? `&vehiculeId=${vehiculeId}` : ''}
        choix={
          <label>
            Véhicule
            <select value={vehiculeId} onChange={(e) => setVehiculeId(e.target.value)}>
              <option value="">Tous</option>
              {parc?.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.immatriculation} · {v.libelle}
                </option>
              ))}
            </select>
          </label>
        }
        creer={gerer && enService.length > 0}
        formulaire={({ direct, ...suite }) =>
          direct ? <DialoguePleinPaye vehicules={enService} {...suite} /> : <DialogueBonVehicule vehicules={enService} {...suite} />
        }
      />
    </>
  )
}

/** Bons des génératrices : montant libre et gallons obligatoires. */
export function BonsGeneratrices() {
  const { gerer } = useAccesVehicules()
  const { donnees: generatrices } = useDonnees<Generatrice[]>('/api/vehicules/generatrices')
  const [bienId, setBienId] = useState('')
  const enService = generatrices?.filter((g) => !g.reformee) ?? []
  return (
    <>
      {generatrices && enService.length === 0 && (
        <p className="alerte alerte-info">
          Aucune génératrice en service. Elle s'enregistre une seule fois, dans <Link to="/patrimoine/biens">Patrimoine, Biens</Link>,
          avec la catégorie « Groupe électrogène ».
        </p>
      )}
      <ListeBons
        genre="generatrice"
        filtre={bienId ? `&bienId=${bienId}` : ''}
        choix={
          <label>
            Génératrice
            <select value={bienId} onChange={(e) => setBienId(e.target.value)}>
              <option value="">Toutes</option>
              {generatrices?.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.numeroInventaire} · {g.libelle}
                </option>
              ))}
            </select>
          </label>
        }
        creer={gerer && enService.length > 0}
        formulaire={({ bon, onFermer, onFait }) => (
          <DialogueBonGeneratrice generatrices={enService} bon={bon} onFermer={onFermer} onFait={onFait} />
        )}
      />
    </>
  )
}

interface Suite {
  bon?: Bon
  onFermer: () => void
  /** {@code aSigner} : bons qui viennent d'être remis, à faire signer tout de suite. */
  onFait: (aSigner?: Bon) => void
}

/** Liste des bons d'une période, pour les véhicules ou les génératrices. */
function ListeBons({
  genre,
  filtre,
  choix,
  creer,
  formulaire,
}: {
  genre: 'vehicule' | 'generatrice'
  filtre: string
  choix: React.ReactNode
  creer: boolean
  /** {@code direct} : plein payé à la station, sans bons. */
  formulaire: (suite: Suite & { direct: boolean }) => React.ReactNode
}) {
  const { gerer } = useAccesVehicules()
  const [du, setDu] = useState(debutDuMois)
  const [au, setAu] = useState(aujourdhuiIso)
  const { donnees, erreur, recharger } = useDonnees<Bon[]>(du && au ? `/api/vehicules/bons?du=${du}&au=${au}${filtre}` : null)
  const [fenetre, setFenetre] = useState<{ bon?: Bon; annuler?: boolean; retour?: boolean; direct?: boolean; signer?: boolean } | null>(null)
  const vehicule = genre === 'vehicule'
  const bons = donnees?.filter((b) => (b.vehiculeId != null) === vehicule)
  const valables = bons?.filter((b) => !b.annule) ?? []
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: (aSigner?: Bon) => {
      setFenetre(aSigner ? { bon: aSigner, signer: true } : null)
      recharger()
    },
  }
  return (
    <>
      <div className="titre-page">
        <div className="filtres">
          <Champ libelle="Du" type="date" max={au} valeur={du} onChange={setDu} />
          <Champ libelle="Au" type="date" min={du} valeur={au} onChange={setAu} />
          {choix}
        </div>
        {creer && (
          <div className="barre-actions">
            {vehicule && (
              <button className="secondaire" onClick={() => setFenetre({ direct: true })}>
                Enregistrer un plein payé
              </button>
            )}
            <button onClick={() => setFenetre({})}>{vehicule ? 'Remettre des bons' : 'Nouveau bon'}</button>
          </div>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {bons?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun bon sur cette période.</strong>
        </div>
      )}
      {bons && bons.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Numéro</th>
              <th>{vehicule ? 'Véhicule' : 'Génératrice'}</th>
              <th>Date</th>
              <th>Carburant</th>
              {vehicule && <th>Compteur</th>}
              <th>Gallons</th>
              <th>Montant</th>
              <th>Station</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {bons.map((b) => (
              <tr key={b.id} className={b.annule ? 'ligne-annulee' : undefined}>
                <td>
                  {b.numero}
                  {retourAttendu(b) && (
                    <div>
                      <span className="pastille pastille-ambre">Retour à saisir</span>
                    </div>
                  )}
                  {b.annule && (
                    <div>
                      <span className="pastille pastille-brique">Annulé</span> <span className="discret">{b.motifAnnulation}</span>
                    </div>
                  )}
                </td>
                <td>
                  {vehicule ? <Link to={`/vehicules/parc/${b.vehiculeId}`}>{b.beneficiaire}</Link> : b.beneficiaire}
                  {b.direction && <div className="discret">Bons de : {b.direction}</div>}
                </td>
                <td>{dateFr(b.date)}</td>
                <td>{LIBELLES_CARBURANT[b.carburant]}</td>
                {vehicule && <td>{km(b.kilometrage)}</td>}
                <td>{gallons(b.gallons)}</td>
                <td>
                  {htg(b.montant)}
                  {(vehicule || b.deReserve) && <div className="discret">{detailPaiement(b)}</div>}
                  <NumerosDeBons plages={b.numeros} />
                </td>
                <td>
                  {b.station}
                  {b.retirePar && <div className="discret">Retiré par {b.retirePar}</div>}
                  <EtatSignature remise={remiseBon(b)} remettre={gerer} onFait={recharger} />
                </td>
                {gerer && (
                  <td>
                    {!b.annule && (
                      <>
                        {retourAttendu(b) && (
                          <button className="lien" onClick={() => setFenetre({ bon: b, retour: true })}>
                            Saisir le retour
                          </button>
                        )}
                        <button className="lien" onClick={() => setFenetre({ bon: b })}>
                          Modifier
                        </button>
                        <button className="lien" onClick={() => setFenetre({ bon: b, annuler: true })}>
                          Annuler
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
              <th scope="row" colSpan={vehicule ? 5 : 4}>
                Total, hors bons annulés
              </th>
              <th>{totalGallons(valables)}</th>
              <th colSpan={gerer ? 3 : 2}>{htg(arrondi(valables.reduce((s, b) => s + b.montant, 0)))}</th>
            </tr>
          </tfoot>
        </table>
      )}
      {fenetre?.retour && fenetre.bon && <DialogueRetourBon bon={fenetre.bon} onFermer={suite.onFermer} onFait={() => suite.onFait()} />}
      {fenetre?.signer && fenetre.bon && <DialogueSignature remise={remiseBon(fenetre.bon)} onFermer={suite.onFermer} onFait={() => suite.onFait()} />}
      {fenetre &&
        !fenetre.annuler &&
        !fenetre.retour &&
        !fenetre.signer &&
        (fenetre.bon?.deReserve ? (
          <DialogueSortieReserve bon={fenetre.bon} vehicules={[]} generatrices={[]} {...suite} />
        ) : (
          formulaire({ bon: fenetre.bon, direct: fenetre.direct ?? fenetre.bon?.achatDirect ?? false, ...suite })
        ))}
      {fenetre?.annuler && fenetre.bon && (
        <DialogueConfirmation
          titre={`Annuler ${fenetre.bon.numero}`}
          message="Le numéro est gardé et ne compte plus dans les totaux."
          bouton={fenetre.bon.deReserve ? 'Annuler la sortie' : fenetre.bon.achatDirect ? 'Annuler le plein' : 'Annuler le bon'}
          url={`/api/vehicules/bons/${fenetre.bon.id}/annulation`}
          motif="obligatoire"
          {...suite}
        />
      )}
    </>
  )
}

/** Onglet « Carburant » d'un véhicule : ses bons des douze derniers mois. */
export function BonsDuVehicule({ vehiculeId }: { vehiculeId: number }) {
  const au = aujourdhuiIso()
  const du = `${Number(au.slice(0, 4)) - 1}${au.slice(4, 7)}-01`
  const { donnees, erreur } = useDonnees<Bon[]>(`/api/vehicules/bons?du=${du}&au=${au}&vehiculeId=${vehiculeId}`)
  const valables = donnees?.filter((b) => !b.annule) ?? []
  return (
    <>
      <p className="aide">
        Bons et pleins depuis le {dateFr(du)}. <Link to="/vehicules/carburant?onglet=vehicules">Remettre des bons ou enregistrer un plein</Link>
      </p>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && valables.length === 0 && <p className="discret">Aucun bon.</p>}
      {valables.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Numéro</th>
              <th>Date</th>
              <th>Compteur</th>
              <th>Gallons</th>
              <th>Montant</th>
            </tr>
          </thead>
          <tbody>
            {valables.map((b) => (
              <tr key={b.id}>
                <td>{b.numero}</td>
                <td>{dateFr(b.date)}</td>
                <td>{km(b.kilometrage)}</td>
                <td>{gallons(b.gallons)}</td>
                <td>
                  {htg(b.montant)}
                  <div className="discret">{detailPaiement(b)}</div>
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row" colSpan={3}>
                Total
              </th>
              <th>{totalGallons(valables)}</th>
              <th>{htg(arrondi(valables.reduce((s, b) => s + b.montant, 0)))}</th>
            </tr>
          </tfoot>
        </table>
      )}
    </>
  )
}

/** Champs communs aux deux formulaires de bon. */
function useChampsBon(b?: Bon) {
  const [f, setF] = useState({
    date: b?.date ?? aujourdhuiIso(),
    gallons: b?.gallons != null ? String(b.gallons) : '',
    montant: b ? String(b.montant) : '',
    station: b?.station ?? '',
    observations: b?.observations ?? '',
  })
  const [qui, setQui] = useState(() => personne(b?.retireParId, b?.retirePar))
  return {
    f,
    champ: (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) }),
    // Celui qui retire les bons ou le carburant.
    retrait: { retireParId: agentDe(qui), retirePar: nomDe(qui) },
    champRetrait: { valeur: qui, onChange: setQui },
  }
}

/** Crée le bon, ou modifie celui qui existe. */
const envoyerBon = (b: Bon | undefined, corps: Record<string, unknown>) =>
  b ? api.put<Bon>(`/api/vehicules/bons/${b.id}`, { ...corps, version: b.version }) : api.post<Bon>('/api/vehicules/bons', corps)

/** Formulaire d'un bon remis pour un véhicule. */
function DialogueBonVehicule({ vehicules, bon: b, onFermer, onFait }: { vehicules: LigneVehicule[] } & Suite) {
  const [vehiculeId, setVehiculeId] = useState(String(b?.vehiculeId ?? ''))
  // Le carburant est celui du véhicule : la fiche le donne.
  const { donnees: v } = useDonnees<FicheVehicule>(vehiculeId ? `/api/vehicules/parc/${vehiculeId}` : null)
  const [kilometrage, setKilometrage] = useState(b?.kilometrage != null ? String(b.kilometrage) : '')
  const [nombres, setNombres] = useState(() => enSaisie(b?.coupures))
  const [numeros, setNumeros] = useState<Record<string, string>>({})
  const duStock = useStockDisponible(b?.coupures)
  // Un bon d'entité ne sort pas du stock : ses bons ont déjà été remis.
  const stock = b?.directionId == null ? duStock : undefined
  const { f, champ, retrait, champRetrait } = useChampsBon(b)
  const libelles = Object.fromEntries(vehicules.map((x) => [String(x.id), `${x.immatriculation} · ${x.libelle}`]))
  const carburant = v && v.id === Number(vehiculeId) ? (v.carburant === 'DIESEL' ? 'DIESEL' : 'GAZOLINE') : null
  return (
    <FormulaireDialogue
      titre={b ? `Modifier ${b.numero}` : 'Remettre des bons'}
      icone="carburant"
      teinte="ambre"
      intro={b ? `${b.beneficiaire}. Le véhicule et le kilométrage ne changent pas.` : 'Indiquez combien de bons de chaque valeur sont remis.'}
      onFermer={onFermer}
      envoyer={async () => {
        const bon = await envoyerBon(b, {
          vehiculeId: nombre(vehiculeId),
          kilometrage: nombre(kilometrage),
          date: f.date,
          carburant: b?.carburant ?? carburant,
          coupures: enCoupures(nombres),
          numeros: enNumeros(numeros),
          gallons: nombre(f.gallons),
          station: texte(f.station),
          ...retrait,
          observations: texte(f.observations),
        })
        onFait(!b && bon?.aSigner ? bon : undefined)
      }}
    >
      {!b && <Choix libelle="Véhicule" vide="— Choisir —" valeur={vehiculeId} onChange={setVehiculeId} libelles={libelles} />}
      {b?.signee ? (
        <p className="alerte alerte-info">La réception est signée : les bons, la date et la personne ne changent plus.</p>
      ) : (
        <>
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
          <ChampsBons legende="Bons remis" nombres={nombres} onChange={setNombres} stock={stock} numeros={numeros} onNumeros={stock ? setNumeros : undefined} />
        </>
      )}
      {!b && (
        <Champ
          libelle="Kilométrage au compteur"
          type="number"
          min={0}
          valeur={kilometrage}
          onChange={setKilometrage}
          aide={v ? `Dernier relevé : ${km(v.kilometrage)}. À laisser vide si le plein n'est pas encore fait.` : undefined}
        />
      )}
      <Champ
        libelle="Gallons"
        type="number"
        min={0.01}
        step="0.01"
        required={b?.gallons != null}
        aide={b ? undefined : 'Obligatoires au plus tard au retour du chauffeur.'}
        {...champ('gallons')}
      />
      <Champ libelle="Station" maxLength={150} {...champ('station')} />
      {!b?.signee && <ChoixPersonne libelle="Retiré par" requis={b?.directionId != null} {...champRetrait} />}
      <Texte libelle="Observations" {...champ('observations')} />
    </FormulaireDialogue>
  )
}

/** Plein d'un véhicule payé à la station, sans bons, avec sa facture (Orelus, 28 déc. 2026). */
function DialoguePleinPaye({ vehicules, bon: b, onFermer, onFait }: { vehicules: LigneVehicule[] } & Suite) {
  const [vehiculeId, setVehiculeId] = useState(String(b?.vehiculeId ?? ''))
  // Le carburant est celui du véhicule : la fiche le donne.
  const { donnees: v } = useDonnees<FicheVehicule>(vehiculeId ? `/api/vehicules/parc/${vehiculeId}` : null)
  const [kilometrage, setKilometrage] = useState(b?.kilometrage != null ? String(b.kilometrage) : '')
  const { f, champ, retrait, champRetrait } = useChampsBon(b)
  const libelles = Object.fromEntries(vehicules.map((x) => [String(x.id), `${x.immatriculation} · ${x.libelle}`]))
  const carburant = v && v.id === Number(vehiculeId) ? (v.carburant === 'DIESEL' ? 'DIESEL' : 'GAZOLINE') : null
  const facture = useFacture('PLEIN')
  return (
    <FormulaireDialogue
      titre={b ? `Modifier ${b.numero}` : 'Enregistrer un plein payé'}
      icone="carburant"
      teinte="ambre"
      intro={
        b
          ? `${b.beneficiaire}. Le véhicule et le kilométrage ne changent pas.`
          : 'Pour un plein payé à la station, sans bons. Si le chauffeur a payé avec des bons, utilisez « Remettre des bons ».'
      }
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        const corps = {
          achatDirect: true,
          vehiculeId: nombre(vehiculeId),
          kilometrage: nombre(kilometrage),
          date: f.date,
          carburant: b?.carburant ?? carburant,
          gallons: nombre(f.gallons),
          montant: nombre(f.montant),
          station: texte(f.station),
          ...retrait,
          observations: texte(f.observations),
        }
        if (b) await envoyerBon(b, corps)
        else await facture.envoyer(() => envoyerBon(undefined, corps))
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          {!b && <Choix libelle="Véhicule" vide="— Choisir —" valeur={vehiculeId} onChange={setVehiculeId} libelles={libelles} />}
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
          <Champ libelle="Gallons" type="number" required min={0.01} step="0.01" {...champ('gallons')} />
          <Champ libelle="Montant (HTG)" type="number" required min={0.01} step="0.01" {...champ('montant')} />
          {!b && (
            <Champ
              libelle="Kilométrage au compteur"
              type="number"
              required
              min={0}
              valeur={kilometrage}
              onChange={setKilometrage}
              aide={v ? `Dernier relevé : ${km(v.kilometrage)}.` : undefined}
            />
          )}
          <Champ libelle="Station" maxLength={150} {...champ('station')} />
          <ChoixPersonne libelle="Chauffeur" {...champRetrait} />
          <Texte libelle="Observations" {...champ('observations')} />
          {!b && facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Carburant pris dans la réserve, pour un véhicule ou une génératrice ; SIGA calcule son prix (Orelus, 28 déc. 2026). */
export function DialogueSortieReserve({
  vehicules,
  generatrices,
  bon: b,
  onFermer,
  onFait,
}: { vehicules: LigneVehicule[]; generatrices: Generatrice[] } & Suite) {
  // Une seule liste : « v3 » est le véhicule 3, « g9 » la génératrice 9.
  const [pour, setPour] = useState(b ? (b.vehiculeId != null ? `v${b.vehiculeId}` : `g${b.bienId}`) : '')
  const vehiculeId = pour.startsWith('v') ? Number(pour.slice(1)) : null
  const { donnees: v } = useDonnees<FicheVehicule>(vehiculeId != null && !b ? `/api/vehicules/parc/${vehiculeId}` : null)
  const [kilometrage, setKilometrage] = useState(b?.kilometrage != null ? String(b.kilometrage) : '')
  const [duGenerateur, setDuGenerateur] = useState<CarburantPompe>('DIESEL')
  const { f, champ, retrait, champRetrait } = useChampsBon(b)
  const libelles = Object.fromEntries([
    ...vehicules.map((x) => [`v${x.id}`, `Véhicule ${x.immatriculation} · ${x.libelle}`]),
    ...generatrices.map((g) => [`g${g.id}`, `Génératrice ${g.numeroInventaire} · ${g.libelle}`]),
  ])
  // Le carburant d'un véhicule est donné par sa fiche ; celui d'une génératrice se choisit.
  const carburant = b?.carburant ?? (vehiculeId == null ? duGenerateur : v?.id === vehiculeId ? (v.carburant === 'DIESEL' ? 'DIESEL' : 'GAZOLINE') : null)
  return (
    <FormulaireDialogue
      titre={b ? `Modifier ${b.numero}` : 'Sortir du carburant'}
      icone="carburant"
      teinte="ambre"
      intro={b ? `${b.beneficiaire}. Le montant suit les gallons.` : "Le montant se calcule tout seul, d'après le prix d'achat."}
      onFermer={onFermer}
      envoyer={async () => {
        await envoyerBon(b, {
          deReserve: true,
          vehiculeId,
          bienId: vehiculeId == null ? Number(pour.slice(1)) : null,
          kilometrage: vehiculeId == null ? null : nombre(kilometrage),
          date: f.date,
          carburant,
          gallons: nombre(f.gallons),
          ...retrait,
          observations: texte(f.observations),
        })
        onFait()
      }}
    >
      {!b && <Choix libelle="Pour" vide="— Choisir —" valeur={pour} onChange={setPour} libelles={libelles} />}
      {!b && pour.startsWith('g') && (
        <Choix libelle="Carburant" valeur={duGenerateur} onChange={setDuGenerateur} libelles={CARBURANTS_POMPE} />
      )}
      <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
      <Champ libelle="Gallons" type="number" required min={0.01} step="0.01" {...champ('gallons')} />
      {!b && vehiculeId != null && (
        <Champ
          libelle="Kilométrage au compteur"
          type="number"
          required
          min={0}
          valeur={kilometrage}
          onChange={setKilometrage}
          aide={v ? `Dernier relevé : ${km(v.kilometrage)}.` : undefined}
        />
      )}
      <ChoixPersonne libelle="Retiré par" {...champRetrait} />
      <Texte libelle="Observations" {...champ('observations')} />
    </FormulaireDialogue>
  )
}

/** Formulaire d'un bon remis pour une génératrice. */
function DialogueBonGeneratrice({ generatrices, bon: b, onFermer, onFait }: { generatrices: Generatrice[] } & Suite) {
  const [bienId, setBienId] = useState(String(b?.bienId ?? (generatrices.length === 1 ? generatrices[0].id : '')))
  const [carburant, setCarburant] = useState<'DIESEL' | 'GAZOLINE'>(b?.carburant === 'GAZOLINE' ? 'GAZOLINE' : 'DIESEL')
  const { f, champ, retrait, champRetrait } = useChampsBon(b)
  const libelles = Object.fromEntries(generatrices.map((g) => [String(g.id), `${g.numeroInventaire} · ${g.libelle}`]))
  // Un ancien bon peut concerner une génératrice réformée depuis.
  if (b?.bienId && !libelles[b.bienId]) libelles[b.bienId] = b.beneficiaire
  const facture = useFacture('GENERATRICE')
  return (
    <FormulaireDialogue
      titre={b ? `Modifier le bon ${b.numero}` : 'Nouveau bon de carburant'}
      icone="carburant"
      teinte="ambre"
      intro={b ? 'Le numéro du bon ne change pas.' : 'Le numéro du bon est donné automatiquement.'}
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        const corps = {
          bienId: nombre(bienId),
          date: f.date,
          carburant,
          gallons: nombre(f.gallons),
          montant: nombre(f.montant),
          station: texte(f.station),
          ...retrait,
          observations: texte(f.observations),
        }
        if (b) await envoyerBon(b, corps)
        else await facture.envoyer(() => envoyerBon(undefined, corps))
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <Choix libelle="Génératrice" vide="— Choisir —" valeur={bienId} onChange={setBienId} libelles={libelles} />
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
          <Choix libelle="Carburant" valeur={carburant} onChange={setCarburant} libelles={CARBURANTS_POMPE} />
          <Champ libelle="Gallons" type="number" required min={0.01} step="0.01" {...champ('gallons')} />
          <Champ libelle="Montant (HTG)" type="number" required min={0.01} step="0.01" {...champ('montant')} />
          <Champ libelle="Station" maxLength={150} {...champ('station')} />
          <ChoixPersonne libelle="Retiré par" {...champRetrait} />
          <Texte libelle="Observations" {...champ('observations')} />
          {!b && facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}
