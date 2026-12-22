import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ, Choix, Texte } from './Champs.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { gallons, htg, moisFr, nombre, texte } from './formats.ts'
import { LIBELLES_CARBURANT, type Bon, type Dotation, type Generatrice } from './types.ts'

/** Carburant : fiches des directions et services, et bons des génératrices (gallons et montant). */
export default function PageCarburant() {
  const [params, setParams] = useSearchParams()
  const bons = params.get('onglet') === 'bons'
  return (
    <section>
      <h1>Carburant</h1>
      <div className="barre-actions" role="tablist">
        <button role="tab" aria-selected={!bons} className={bons ? 'secondaire' : ''} onClick={() => setParams({})}>
          Fiches des directions et services
        </button>
        <button role="tab" aria-selected={bons} className={bons ? '' : 'secondaire'} onClick={() => setParams({ onglet: 'bons' })}>
          Bons des génératrices
        </button>
      </div>
      {bons ? <Bons /> : <Dotations />}
    </section>
  )
}

function Dotations() {
  const { gerer } = useAccesVehicules()
  const [mois, setMois] = useState(aujourdhuiIso().slice(0, 7))
  const { donnees, erreur, recharger } = useDonnees<Dotation[]>(`/api/vehicules/dotations?mois=${mois}`)
  const [fenetre, setFenetre] = useState<{ dotation?: Dotation; supprimer?: boolean } | null>(null)
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  const fait = () => {
    setFenetre(null)
    recharger()
  }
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
        </div>
        {gerer && (
          <div className="barre-actions">
            <button className="secondaire" onClick={reconduire}>
              Reprendre le mois précédent
            </button>
            <button onClick={() => setFenetre({})}>Nouvelle dotation</button>
          </div>
        )}
      </div>
      {message && <p className={`alerte ${message.erreur ? 'alerte-erreur' : 'alerte-info'}`}>{message.texte}</p>}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucune fiche dotée en {moisFr(mois)}.</strong>
        </div>
      )}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Direction ou service</th>
              <th>Fiches</th>
              <th>Remises le</th>
              <th>Reçues par</th>
              <th>Observations</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {donnees.map((d) => (
              <tr key={d.id}>
                <td>{d.direction}</td>
                <td>{d.nombreFiches}</td>
                <td>{d.dateRemise ? dateFr(d.dateRemise) : <span className="pastille pastille-ambre">À remettre</span>}</td>
                <td>{d.recuPar}</td>
                <td>{d.observations}</td>
                {gerer && (
                  <td>
                    <button className="lien" onClick={() => setFenetre({ dotation: d })}>
                      Modifier
                    </button>
                    <button className="lien" onClick={() => setFenetre({ dotation: d, supprimer: true })}>
                      Supprimer
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">Total</th>
              <th colSpan={gerer ? 5 : 4}>{donnees.reduce((s, d) => s + d.nombreFiches, 0)} fiches</th>
            </tr>
          </tfoot>
        </table>
      )}
      {fenetre && !fenetre.supprimer && (
        <DialogueDotation mois={mois} dotation={fenetre.dotation} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre?.supprimer && fenetre.dotation && (
        <DialogueConfirmation
          titre="Confirmer la suppression"
          message={`Supprimer la dotation de ${fenetre.dotation.direction} pour ${moisFr(mois)} ?`}
          bouton="Supprimer"
          url={`/api/vehicules/dotations/${fenetre.dotation.id}`}
          suppression
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
    </>
  )
}

function DialogueDotation({ mois, dotation: d, onFermer, onFait }: { mois: string; dotation?: Dotation; onFermer: () => void; onFait: () => void }) {
  const { donnees: entites } = useDonnees<EntiteVue[]>(d ? null : '/api/organigramme')
  const [directionId, setDirectionId] = useState<number | null>(d?.directionId ?? null)
  const [nombreFiches, setNombreFiches] = useState(d ? String(d.nombreFiches) : '')
  const [dateRemise, setDateRemise] = useState(d?.dateRemise ?? '')
  const [recuPar, setRecuPar] = useState(d?.recuPar ?? '')
  const [observations, setObservations] = useState(d?.observations ?? '')
  return (
    <FormulaireDialogue
      titre={d ? `Dotation de ${d.direction}` : 'Nouvelle dotation'}
      icone="carburant"
      teinte="ambre"
      intro={`Fiches de carburant pour ${moisFr(mois)}.`}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          mois,
          directionId,
          nombreFiches: nombre(nombreFiches),
          dateRemise: texte(dateRemise),
          recuPar: texte(recuPar),
          observations: texte(observations),
          version: d?.version,
        }
        await (d ? api.put(`/api/vehicules/dotations/${d.id}`, corps) : api.post('/api/vehicules/dotations', corps))
        onFait()
      }}
    >
      {!d && (
        <ChoixEntite
          libelle="Direction ou service"
          // Le Conseil d'administration ne reçoit pas de dotation (D-55).
          entites={(entites ?? []).filter((e) => e.type !== 'CONSEIL_ADMINISTRATION')}
          valeur={directionId}
          onChange={setDirectionId}
        />
      )}
      <Champ libelle="Nombre de fiches" type="number" min={1} max={10000} required valeur={nombreFiches} onChange={setNombreFiches} />
      <Champ libelle="Remises le" type="date" max={aujourdhuiIso()} valeur={dateRemise} onChange={setDateRemise} />
      <Champ libelle="Reçues par" maxLength={150} valeur={recuPar} onChange={setRecuPar} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}

function Bons() {
  const { gerer } = useAccesVehicules()
  const [du, setDu] = useState(`${aujourdhuiIso().slice(0, 7)}-01`)
  const [au, setAu] = useState(aujourdhuiIso())
  const [bienId, setBienId] = useState('')
  const { donnees: generatrices } = useDonnees<Generatrice[]>('/api/vehicules/generatrices')
  const { donnees, erreur, recharger } = useDonnees<Bon[]>(
    du && au ? `/api/vehicules/bons?du=${du}&au=${au}${bienId && `&bienId=${bienId}`}` : null,
  )
  const [fenetre, setFenetre] = useState<{ bon?: Bon; annuler?: boolean } | null>(null)
  const enService = generatrices?.filter((g) => !g.reformee) ?? []
  const valables = donnees?.filter((b) => !b.annule) ?? []
  const fait = () => {
    setFenetre(null)
    recharger()
  }
  return (
    <>
      {generatrices && enService.length === 0 && (
        <p className="alerte alerte-info">
          Aucune génératrice en service. Elle s'enregistre une seule fois, dans <Link to="/patrimoine/biens">Patrimoine, Biens</Link>,
          avec la catégorie « Groupe électrogène ».
        </p>
      )}
      <div className="titre-page">
        <div className="filtres">
          <Champ libelle="Du" type="date" max={au} valeur={du} onChange={setDu} />
          <Champ libelle="Au" type="date" min={du} valeur={au} onChange={setAu} />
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
        </div>
        {gerer && enService.length > 0 && <button onClick={() => setFenetre({})}>Nouveau bon</button>}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun bon sur cette période.</strong>
        </div>
      )}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Bon</th>
              <th>Génératrice</th>
              <th>Date</th>
              <th>Carburant</th>
              <th>Gallons</th>
              <th>Montant</th>
              <th>Station</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {donnees.map((b) => (
              <tr key={b.id} className={b.annule ? 'ligne-annulee' : undefined}>
                <td>
                  {b.numero}
                  {b.annule && (
                    <div>
                      <span className="pastille pastille-brique">Annulé</span> <span className="discret">{b.motifAnnulation}</span>
                    </div>
                  )}
                </td>
                <td>{b.generatrice}</td>
                <td>{dateFr(b.date)}</td>
                <td>{LIBELLES_CARBURANT[b.carburant]}</td>
                <td>{gallons(b.gallons)}</td>
                <td>{htg(b.montant)}</td>
                <td>
                  {b.station}
                  {b.retirePar && <div className="discret">Retiré par {b.retirePar}</div>}
                </td>
                {gerer && (
                  <td>
                    {!b.annule && (
                      <>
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
              <th scope="row" colSpan={4}>
                Total, hors bons annulés
              </th>
              <th>{gallons(valables.reduce((s, b) => s + b.gallons, 0))}</th>
              <th colSpan={gerer ? 3 : 2}>{htg(Math.round(valables.reduce((s, b) => s + b.montant, 0) * 100) / 100)}</th>
            </tr>
          </tfoot>
        </table>
      )}
      {fenetre && !fenetre.annuler && (
        <DialogueBon generatrices={enService} bon={fenetre.bon} onFermer={() => setFenetre(null)} onFait={fait} />
      )}
      {fenetre?.annuler && fenetre.bon && (
        <DialogueConfirmation
          titre={`Annuler le bon ${fenetre.bon.numero}`}
          message="Le bon garde son numéro et ne compte plus dans les totaux."
          bouton="Annuler le bon"
          url={`/api/vehicules/bons/${fenetre.bon.id}/annulation`}
          motif="obligatoire"
          onFermer={() => setFenetre(null)}
          onFait={fait}
        />
      )}
    </>
  )
}

function DialogueBon({
  generatrices,
  bon: b,
  onFermer,
  onFait,
}: {
  generatrices: Generatrice[]
  bon?: Bon
  onFermer: () => void
  onFait: () => void
}) {
  const [bienId, setBienId] = useState(String(b?.bienId ?? (generatrices.length === 1 ? generatrices[0].id : '')))
  const [carburant, setCarburant] = useState<'DIESEL' | 'GAZOLINE'>(b?.carburant === 'GAZOLINE' ? 'GAZOLINE' : 'DIESEL')
  const [f, setF] = useState({
    date: b?.date ?? aujourdhuiIso(),
    gallons: b ? String(b.gallons) : '',
    montant: b ? String(b.montant) : '',
    station: b?.station ?? '',
    retirePar: b?.retirePar ?? '',
    observations: b?.observations ?? '',
  })
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  const libelles = Object.fromEntries(generatrices.map((g) => [String(g.id), `${g.numeroInventaire} · ${g.libelle}`]))
  // Un ancien bon peut concerner une génératrice réformée depuis.
  if (b && !libelles[b.bienId]) libelles[b.bienId] = b.generatrice
  return (
    <FormulaireDialogue
      titre={b ? `Modifier le bon ${b.numero}` : 'Nouveau bon de carburant'}
      icone="carburant"
      teinte="ambre"
      intro={b ? 'Le numéro du bon ne change pas.' : 'Le numéro du bon est donné automatiquement.'}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          bienId: nombre(bienId),
          date: f.date,
          carburant,
          gallons: nombre(f.gallons),
          montant: nombre(f.montant),
          station: texte(f.station),
          retirePar: texte(f.retirePar),
          observations: texte(f.observations),
          version: b?.version,
        }
        await (b ? api.put(`/api/vehicules/bons/${b.id}`, corps) : api.post('/api/vehicules/bons', corps))
        onFait()
      }}
    >
      <Choix libelle="Génératrice" vide="— Choisir —" valeur={bienId} onChange={setBienId} libelles={libelles} />
      <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
      <Choix libelle="Carburant" valeur={carburant} onChange={setCarburant} libelles={{ DIESEL: 'Diesel', GAZOLINE: 'Gazoline' }} />
      <Champ libelle="Gallons" type="number" required min={0.01} step="0.01" {...champ('gallons')} />
      <Champ libelle="Montant (HTG)" type="number" required min={0.01} step="0.01" {...champ('montant')} />
      <Champ libelle="Station" maxLength={150} {...champ('station')} />
      <Champ libelle="Retiré par" maxLength={150} {...champ('retirePar')} />
      <Texte libelle="Observations" {...champ('observations')} />
    </FormulaireDialogue>
  )
}
