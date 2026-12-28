import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { useAccesVehicules } from './acces.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import ChampsBons from './ChampsBons.tsx'
import ChoixPersonne from './ChoixPersonne.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { DialogueSignalement } from './DialogueSignalement.tsx'
import DialogueRetourBon from './DialogueRetourBon.tsx'
import { detailBons, enCoupures, enNumeros, enSaisie, gallons as enGallons, htg, km, moisFr, montantBons, nombre, retourAttendu, texte } from './formats.ts'
import { DialogueIncident } from './Incidents.tsx'
import { agentDe, nomDe, personne } from './personne.ts'
import { remiseBon, remiseDotation } from './remises.ts'
import { DialogueSignature, EtatSignature } from './SignatureBons.tsx'
import { NumerosDeBons } from './StockBons.tsx'
import type { Bon, Dotation, MesBons } from './types.ts'

/** Montant et détail d'une dotation ; les anciennes n'ont qu'un nombre. */
export function BonsDotes({ dotation: d }: { dotation: Dotation }) {
  // Un serveur pas encore à jour n'envoie pas les valeurs.
  if (Object.keys(d.coupures ?? {}).length === 0) return <span className="discret">{d.nombreBons} bons, valeurs non précisées</span>
  return (
    <>
      {htg(montantBons(d.coupures))}
      <div className="discret">{detailBons(d.coupures)}</div>
    </>
  )
}

/** Montant qui reste, avec le détail par valeur. */
export function DetailSolde({ solde }: { solde: Record<string, number> }) {
  return (
    <>
      {htg(montantBons(solde))}
      <div className="discret">{detailBons(solde)}</div>
    </>
  )
}

/**
 * Bons de carburant de son entité : ce qu'elle a reçu, ce que le secrétariat a donné au chauffeur et ce
 * qui reste ; puis les bons remis à l'agent lui-même.
 */
export default function PageMesBons() {
  const { donnees: m, erreur, recharger } = useDonnees<MesBons>('/api/vehicules/mes-bons')
  const [fenetre, setFenetre] = useState<{ bon?: Bon; annuler?: boolean; retour?: boolean; signer?: boolean } | null>(null)
  const [probleme, setProbleme] = useState(false)
  const [incident, setIncident] = useState(false)
  // La logistique et son directeur choisissent le chauffeur ; pour les autres, c'est celui qui déclare.
  const { gerer, declarer = gerer } = useAccesVehicules()
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      recharger()
    },
  }
  const peutDonner = m?.vehicules.some((v) => v.entites.length > 0) ?? false
  const aConfirmer = m?.aConfirmer ?? []
  const suit = m != null && (m.entites.length > 0 || m.vehicules.length > 0)
  return (
    <section>
      <div className="titre-page">
        <h1>Bons de carburant</h1>
        <div className="barre-actions">
          {m && m.vehicules.length > 0 && (
            <>
              <button className="secondaire" onClick={() => setProbleme(true)}>
                Signaler un problème
              </button>
              <button className="secondaire" onClick={() => setIncident(true)}>
                Accident ou panne
              </button>
            </>
          )}
          {peutDonner && <button onClick={() => setFenetre({})}>Donner des bons au chauffeur</button>}
        </div>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {m && !suit && m.personnels.length === 0 && aConfirmer.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun bon reçu.</strong>
          <p>Les bons apparaissent ici dès que la logistique les a remis.</p>
        </div>
      )}
      {aConfirmer.length > 0 && (
        <>
          <h2>Bons à confirmer</h2>
          <AConfirmer bons={aConfirmer} recharger={recharger} />
        </>
      )}
      {m && suit && (
        <>
          <h2>Bons restants</h2>
          {m.entites.length === 0 && <p className="discret">La logistique n'a pas encore remis de bons.</p>}
          {m.entites.length > 0 && (
            <table className="tableau">
              <thead>
                <tr>
                  <th>Direction ou service</th>
                  <th>Reste</th>
                </tr>
              </thead>
              <tbody>
                {m.entites.map((e) => (
                  <tr key={e.id}>
                    <td>{e.libelle}</td>
                    <td>
                      <DetailSolde solde={e.solde} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          {m.vehicules.length === 0 && (
            <p className="alerte alerte-info">Aucun véhicule n'est affecté à votre direction ou service. La logistique peut en affecter un.</p>
          )}
          <h2>Bons donnés au chauffeur</h2>
          {m.donnes.length === 0 && <p className="discret">Aucun bon donné depuis un an.</p>}
          {m.donnes.length > 0 && <Donnes bons={m.donnes} ouvrir={setFenetre} recharger={recharger} />}
          <h2>Bons reçus de la logistique</h2>
          {m.recus.length === 0 && <p className="discret">Aucune dotation depuis un an.</p>}
          {m.recus.length > 0 && <Recus dotations={m.recus} recharger={recharger} />}
        </>
      )}
      {m && m.personnels.length > 0 && (
        <>
          <h2>Mes bons personnels</h2>
          <Recus dotations={m.personnels} recharger={recharger} />
        </>
      )}
      {m && incident && <DialogueIncident vehicules={m.vehicules} toutLeParc={declarer} onFermer={() => setIncident(false)} onFait={() => setIncident(false)} />}
      {m && probleme && (
        <DialogueSignalement vehicules={m.vehicules} onFermer={() => setProbleme(false)} onFait={() => setProbleme(false)} />
      )}
      {fenetre?.retour && fenetre.bon && <DialogueRetourBon bon={fenetre.bon} {...suite} />}
      {fenetre?.signer && fenetre.bon && <DialogueSignature remise={remiseBon(fenetre.bon)} {...suite} />}
      {m && fenetre && !fenetre.annuler && !fenetre.retour && !fenetre.signer && (
        <DialogueDonner
          mesBons={m}
          bon={fenetre.bon}
          onFermer={suite.onFermer}
          // Les bons donnés se font signer tout de suite, tant que le chauffeur est là.
          onFait={(aSigner) => {
            setFenetre(aSigner ? { bon: aSigner, signer: true } : null)
            recharger()
          }}
        />
      )}
      {fenetre?.annuler && fenetre.bon && (
        <DialogueConfirmation
          titre={`Annuler ${fenetre.bon.numero}`}
          message="Les bons reviennent dans ce qui reste à votre entité. Le numéro est gardé."
          bouton="Annuler le bon"
          url={`/api/vehicules/bons/${fenetre.bon.id}/annulation`}
          motif="obligatoire"
          {...suite}
        />
      )}
    </section>
  )
}

/** Bons que l'agent a reçus comme chauffeur et qu'il n'a pas encore signés. */
function AConfirmer({ bons, recharger }: { bons: Bon[]; recharger: () => void }) {
  return (
    <table className="tableau">
      <thead>
        <tr>
          <th>Numéro</th>
          <th>Date</th>
          <th>Véhicule</th>
          <th>Bons</th>
          <th>Signature</th>
        </tr>
      </thead>
      <tbody>
        {bons.map((b) => (
          <tr key={b.id}>
            <td>{b.numero}</td>
            <td>{dateFr(b.date)}</td>
            <td>{b.beneficiaire}</td>
            <td>
              {htg(b.montant)}
              <div className="discret">{detailBons(b.coupures)}</div>
              <NumerosDeBons plages={b.numeros} />
            </td>
            <td>
              <EtatSignature remise={remiseBon(b)} onFait={recharger} />
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Bons donnés par l'entité à ses chauffeurs. */
function Donnes({
  bons,
  ouvrir,
  recharger,
}: {
  bons: Bon[]
  ouvrir: (f: { bon: Bon; annuler?: boolean; retour?: boolean }) => void
  recharger: () => void
}) {
  return (
    <table className="tableau">
      <thead>
        <tr>
          <th>Numéro</th>
          <th>Date</th>
          <th>Véhicule</th>
          <th>Chauffeur</th>
          <th>Bons</th>
          <th>Gallons</th>
          <th>Compteur</th>
          <th />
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
            <td>{dateFr(b.date)}</td>
            <td>
              {b.beneficiaire}
              <div className="discret">Bons de : {b.direction}</div>
            </td>
            <td>
              {b.retirePar}
              <EtatSignature remise={remiseBon(b)} remettre onFait={recharger} />
            </td>
            <td>
              {htg(b.montant)}
              <div className="discret">{detailBons(b.coupures)}</div>
              <NumerosDeBons plages={b.numeros} />
            </td>
            <td>{enGallons(b.gallons)}</td>
            <td>{km(b.kilometrage)}</td>
            <td>
              {!b.annule && (
                <>
                  {retourAttendu(b) && (
                    <button className="lien" onClick={() => ouvrir({ bon: b, retour: true })}>
                      Saisir le retour
                    </button>
                  )}
                  <button className="lien" onClick={() => ouvrir({ bon: b })}>
                    Modifier
                  </button>
                  <button className="lien" onClick={() => ouvrir({ bon: b, annuler: true })}>
                    Annuler
                  </button>
                </>
              )}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Dotations reçues par l'entité. */
function Recus({ dotations, recharger }: { dotations: Dotation[]; recharger: () => void }) {
  return (
    <table className="tableau">
      <thead>
        <tr>
          <th>Mois</th>
          <th>Bénéficiaire</th>
          <th>Bons</th>
          <th>Remis le</th>
          <th>Reçus par</th>
        </tr>
      </thead>
      <tbody>
        {dotations.map((d) => (
          <tr key={d.id}>
            <td>{moisFr(d.mois)}</td>
            <td>{d.beneficiaire}</td>
            <td>
              <BonsDotes dotation={d} />
              <NumerosDeBons plages={d.numeros} />
            </td>
            <td>{d.dateRemise ? dateFr(d.dateRemise) : <span className="pastille pastille-ambre">Pas encore remis</span>}</td>
            <td>
              {d.recuPar}
              <EtatSignature remise={remiseDotation(d)} onFait={recharger} />
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Formulaire pour donner des bons à un véhicule de l'entité. */
function DialogueDonner({ mesBons: m, bon: b, onFermer, onFait }: { mesBons: MesBons; bon?: Bon; onFermer: () => void; onFait: (aSigner?: Bon) => void }) {
  const utilisables = m.vehicules.filter((v) => v.entites.length > 0)
  const [vehiculeId, setVehiculeId] = useState(String(b?.vehiculeId ?? (utilisables.length === 1 ? utilisables[0].id : '')))
  const vehicule = utilisables.find((v) => v.id === Number(vehiculeId))
  const [source, setSource] = useState('')
  const sources = m.entites.filter((e) => vehicule?.entites.includes(e.id))
  const directionId = b?.directionId ?? (sources.length === 1 ? sources[0].id : (sources.find((e) => e.id === Number(source))?.id ?? null))
  const [nombres, setNombres] = useState(() => enSaisie(b?.coupures))
  const [numeros, setNumeros] = useState<Record<string, string>>({})
  const numerotes = m.recus.some((d) => (d.numeros?.length ?? 0) > 0)
  const [date, setDate] = useState(b?.date ?? aujourdhuiIso())
  const [chauffeur, setChauffeur] = useState(() => personne(b?.retireParId, b?.retirePar))
  const [kilometrage, setKilometrage] = useState('')
  const [gallons, setGallons] = useState(b?.gallons != null ? String(b.gallons) : '')
  const [station, setStation] = useState(b?.station ?? '')
  const [observations, setObservations] = useState(b?.observations ?? '')
  // En modification, les bons déjà donnés par cette saisie sont de nouveau disponibles.
  const solde = { ...m.entites.find((e) => e.id === directionId)?.solde }
  for (const [valeur, n] of Object.entries(b?.coupures ?? {})) solde[valeur] = (solde[valeur] ?? 0) + n
  return (
    <FormulaireDialogue
      titre={b ? `Modifier ${b.numero}` : 'Donner des bons au chauffeur'}
      icone="carburant"
      teinte="ambre"
      intro={b ? `${b.beneficiaire}. Le véhicule et le kilométrage ne changent pas.` : 'Pour un véhicule affecté à votre direction ou service.'}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          vehiculeId: nombre(vehiculeId),
          directionId,
          kilometrage: b ? b.kilometrage : nombre(kilometrage),
          date,
          carburant: b?.carburant ?? (vehicule?.carburant === 'DIESEL' ? 'DIESEL' : 'GAZOLINE'),
          coupures: enCoupures(nombres),
          numeros: enNumeros(numeros),
          gallons: nombre(gallons),
          station: texte(station),
          retireParId: agentDe(chauffeur),
          retirePar: nomDe(chauffeur),
          observations: texte(observations),
          version: b?.version,
        }
        const bon = await (b ? api.put<Bon>(`/api/vehicules/bons/${b.id}`, corps) : api.post<Bon>('/api/vehicules/bons', corps))
        onFait(!b && bon?.aSigner ? bon : undefined)
      }}
    >
      {!b && (
        <Choix
          libelle="Véhicule"
          vide="— Choisir —"
          valeur={vehiculeId}
          onChange={setVehiculeId}
          libelles={Object.fromEntries(utilisables.map((v) => [String(v.id), v.libelle]))}
        />
      )}
      {!b && sources.length > 1 && (
        <Choix
          libelle="Bons de"
          vide="— Choisir —"
          valeur={source}
          onChange={setSource}
          libelles={Object.fromEntries(sources.map((e) => [String(e.id), e.libelle]))}
        />
      )}
      {b?.signee ? (
        <p className="alerte alerte-info">La réception est signée : les bons, la date et le chauffeur ne changent plus.</p>
      ) : (
        <>
          <ChoixPersonne libelle="Chauffeur" requis valeur={chauffeur} onChange={setChauffeur} />
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} valeur={date} onChange={setDate} />
          <ChampsBons legende="Bons donnés" nombres={nombres} onChange={setNombres} solde={solde} numeros={numeros} onNumeros={numerotes ? setNumeros : undefined} />
        </>
      )}
      {!b && (
        <Champ
          libelle="Kilométrage au compteur"
          type="number"
          min={0}
          valeur={kilometrage}
          onChange={setKilometrage}
          aide={vehicule ? `Dernier relevé : ${km(vehicule.kilometrage)}. À laisser vide si le plein n'est pas encore fait.` : undefined}
        />
      )}
      <Champ
        libelle="Gallons"
        type="number"
        min={0.01}
        step="0.01"
        required={b?.gallons != null}
        aide={b ? undefined : 'Obligatoires au plus tard au retour du chauffeur.'}
        valeur={gallons}
        onChange={setGallons}
      />
      <Champ libelle="Station" maxLength={150} valeur={station} onChange={setStation} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}
