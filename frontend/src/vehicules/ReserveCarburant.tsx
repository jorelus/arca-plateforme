import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { useAccesVehicules } from './acces.ts'
import { DialogueSortieReserve } from './Bons.tsx'
import { Champ, Choix, Texte } from './Champs.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { gallons, htg, nombre, texte } from './formats.ts'
import { useFacture } from './useFacture.tsx'
import { CARBURANTS_POMPE, type Bon, type CarburantPompe, type Generatrice, type LigneVehicule, type MouvementReserve, type SituationReserve } from './types.ts'

type Fenetre =
  | { nom: 'achat'; achat?: MouvementReserve }
  | { nom: 'suppression'; id: number }
  | { nom: 'controle' }
  | { nom: 'sortie'; bon?: Bon }
  | { nom: 'annulation'; bon: Bon }

/** Ligne du journal : un achat, un contrôle ou une sortie, qui est un bon de carburant. */
type Ligne = { date: string; mouvement: MouvementReserve; bon?: undefined } | { date: string; bon: Bon; mouvement?: undefined }

/** Carburant acheté en gros (Orelus, 28 déc. 2026) : ce qui reste, les achats avec leur facture, les sorties et les contrôles. */
export default function ReserveCarburant() {
  const { gerer } = useAccesVehicules()
  const [du, setDu] = useState(`${aujourdhuiIso().slice(0, 7)}-01`)
  const [au, setAu] = useState(aujourdhuiIso)
  const periode = du && au ? `?du=${du}&au=${au}` : null
  const { donnees: s, erreur, recharger } = useDonnees<SituationReserve>(periode && `/api/vehicules/reserve${periode}`)
  const { donnees: bons, recharger: rechargerBons } = useDonnees<Bon[]>(periode && `/api/vehicules/bons${periode}`)
  const { donnees: parc } = useDonnees<LigneVehicule[]>('/api/vehicules/parc')
  const { donnees: generatrices } = useDonnees<Generatrice[]>('/api/vehicules/generatrices')
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      recharger()
      rechargerBons()
    },
  }
  const lignes: Ligne[] = [
    ...(s?.mouvements ?? []).map((m) => ({ date: m.date, mouvement: m })),
    ...(bons ?? []).filter((b) => b.deReserve).map((b) => ({ date: b.date, bon: b })),
  ].sort((a, b) => b.date.localeCompare(a.date))
  const restes = s?.restes ?? []
  const vide = restes.every((r) => r.gallons === 0)
  return (
    <>
      <div className="titre-page">
        <div className="filtres">
          <Champ libelle="Du" type="date" max={au} valeur={du} onChange={setDu} />
          <Champ libelle="Au" type="date" min={du} valeur={au} onChange={setAu} />
        </div>
        {gerer && s && (
          <div className="barre-actions">
            {!vide && (
              <>
                <button className="secondaire" onClick={() => setFenetre({ nom: 'controle' })}>
                  Contrôler la réserve
                </button>
                <button className="secondaire" onClick={() => setFenetre({ nom: 'sortie' })}>
                  Sortir du carburant
                </button>
              </>
            )}
            <button onClick={() => setFenetre({ nom: 'achat' })}>Enregistrer un achat</button>
          </div>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {s && (
        <>
          <h2>Ce qu'il reste aujourd'hui</h2>
          <table className="tableau">
            <thead>
              <tr>
                <th>Carburant</th>
                <th className="nombre">Gallons</th>
                <th className="nombre">Valeur au prix d'achat</th>
                <th className="nombre">Écart accepté au contrôle</th>
              </tr>
            </thead>
            <tbody>
              {restes.map((r) => (
                <tr key={r.carburant}>
                  <th scope="row">{CARBURANTS_POMPE[r.carburant]}</th>
                  <td className="nombre">
                    <strong>{gallons(r.gallons)}</strong>
                  </td>
                  <td className="nombre">{htg(r.montant)}</td>
                  <td className="nombre">{gallons(r.accepte ?? null)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <h2>Achats, sorties et contrôles</h2>
        </>
      )}
      {s && bons && lignes.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun mouvement sur cette période.</strong>
          {vide && <p>Commencez par enregistrer un achat, ou le carburant que vous avez déjà, avec ce qu'il a coûté.</p>}
        </div>
      )}
      {lignes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Mouvement</th>
              <th>Carburant</th>
              <th className="nombre">Gallons</th>
              <th className="nombre">Montant</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {lignes.map((l) =>
              l.bon ? (
                <LigneSortie key={`b${l.bon.id}`} bon={l.bon} gerer={gerer} ouvrir={setFenetre} />
              ) : (
                <LigneMouvement key={`m${l.mouvement.id}`} mouvement={l.mouvement} gerer={gerer} ouvrir={setFenetre} />
              ),
            )}
          </tbody>
        </table>
      )}
      {fenetre?.nom === 'achat' && <DialogueAchat achat={fenetre.achat} {...suite} />}
      {fenetre?.nom === 'controle' && <DialogueControle restes={restes} {...suite} />}
      {fenetre?.nom === 'sortie' && (
        <DialogueSortieReserve
          bon={fenetre.bon}
          vehicules={parc?.filter((v) => v.statut !== 'REFORME') ?? []}
          generatrices={generatrices?.filter((g) => !g.reformee) ?? []}
          {...suite}
        />
      )}
      {fenetre?.nom === 'suppression' && (
        <DialogueConfirmation
          titre="Supprimer cet achat"
          message="À faire seulement si l'achat a été enregistré par erreur."
          bouton="Supprimer"
          url={`/api/vehicules/reserve/achats/${fenetre.id}`}
          suppression
          {...suite}
        />
      )}
      {fenetre?.nom === 'annulation' && (
        <DialogueConfirmation
          titre={`Annuler ${fenetre.bon.numero}`}
          message="Le carburant revient dans la réserve. Le numéro est gardé."
          bouton="Annuler la sortie"
          url={`/api/vehicules/bons/${fenetre.bon.id}/annulation`}
          motif="obligatoire"
          {...suite}
        />
      )}
    </>
  )
}

interface PropsLigne {
  gerer: boolean
  ouvrir: (f: Fenetre) => void
}

/** Achat ou contrôle de la réserve. */
function LigneMouvement({ mouvement: m, gerer, ouvrir }: { mouvement: MouvementReserve } & PropsLigne) {
  const achat = m.type === 'ACHAT'
  return (
    <tr>
      <td>{dateFr(m.date)}</td>
      <td>
        <strong>{achat ? 'Achat' : 'Contrôle'}</strong>
        {achat && m.fournisseur && `, ${m.fournisseur}`}
        {m.facture && <div className="discret">Facture {m.facture}</div>}
        {!achat && (
          <div className="discret">
            {gallons(m.mesure) || '0 gal'} mesurés. {m.gallons === 0 ? 'Aucun écart.' : m.gallons < 0 ? 'Il en manque.' : 'Il y en a plus que prévu.'}
          </div>
        )}
        {m.anormal && m.ecartCumule != null && (
          <div>
            <span className="pastille pastille-brique">Écart anormal</span>{' '}
            <span className="discret">
              {gallons(Math.abs(m.ecartCumule))} {m.ecartCumule < 0 ? 'manquants' : 'en trop'} sur 30 jours, {gallons(m.ecartAccepte ?? null) || '0 gal'} acceptés.
            </span>
          </div>
        )}
        {m.observations && <div className="discret">{m.observations}</div>}
      </td>
      <td>{CARBURANTS_POMPE[m.carburant]}</td>
      <td className="nombre">
        {m.gallons > 0 && '+ '}
        {gallons(m.gallons)}
      </td>
      <td className="nombre">{htg(m.montant)}</td>
      {gerer && (
        <td>
          {achat && (
            <>
              <button className="lien" onClick={() => ouvrir({ nom: 'achat', achat: m })}>
                Modifier
              </button>
              <button className="lien" onClick={() => ouvrir({ nom: 'suppression', id: m.id })}>
                Supprimer
              </button>
            </>
          )}
        </td>
      )}
    </tr>
  )
}

/** Carburant sorti pour un véhicule ou une génératrice. */
function LigneSortie({ bon: b, gerer, ouvrir }: { bon: Bon } & PropsLigne) {
  return (
    <tr className={b.annule ? 'ligne-annulee' : undefined}>
      <td>{dateFr(b.date)}</td>
      <td>
        <strong>Sortie</strong>, {b.beneficiaire}
        <div className="discret">
          {b.numero}
          {b.retirePar && `, retiré par ${b.retirePar}`}
        </div>
        {b.annule && (
          <div>
            <span className="pastille pastille-brique">Annulée</span> <span className="discret">{b.motifAnnulation}</span>
          </div>
        )}
      </td>
      <td>{CARBURANTS_POMPE[b.carburant as CarburantPompe]}</td>
      <td className="nombre">− {gallons(b.gallons)}</td>
      <td className="nombre">{htg(b.montant)}</td>
      {gerer && (
        <td>
          {!b.annule && (
            <>
              <button className="lien" onClick={() => ouvrir({ nom: 'sortie', bon: b })}>
                Modifier
              </button>
              <button className="lien" onClick={() => ouvrir({ nom: 'annulation', bon: b })}>
                Annuler
              </button>
            </>
          )}
        </td>
      )}
    </tr>
  )
}

interface Suite {
  onFermer: () => void
  onFait: () => void
}

/** Achat de carburant en gros, avec sa facture. */
function DialogueAchat({ achat: a, onFermer, onFait }: { achat?: MouvementReserve } & Suite) {
  const [carburant, setCarburant] = useState<CarburantPompe>(a?.carburant ?? 'DIESEL')
  const [f, setF] = useState({
    date: a?.date ?? aujourdhuiIso(),
    gallons: a ? String(a.gallons) : '',
    montant: a ? String(a.montant) : '',
    fournisseur: a?.fournisseur ?? '',
    facture: a?.facture ?? '',
    observations: a?.observations ?? '',
  })
  // Relie un champ du formulaire à sa valeur.
  const champ = (cle: keyof typeof f) => ({ valeur: f[cle], onChange: (x: string) => setF({ ...f, [cle]: x }) })
  const facture = useFacture('RESERVE')
  return (
    <FormulaireDialogue
      titre={a ? "Modifier l'achat" : 'Enregistrer un achat de carburant'}
      icone="carburant"
      teinte="ambre"
      intro={a ? 'Les sorties déjà faites gardent leur montant.' : 'Carburant acheté en gros, livré en citerne ou en fûts.'}
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      envoyer={async () => {
        const corps = {
          date: f.date,
          carburant,
          gallons: nombre(f.gallons),
          montant: nombre(f.montant),
          fournisseur: texte(f.fournisseur),
          facture: texte(f.facture),
          observations: texte(f.observations),
        }
        if (a) await api.put(`/api/vehicules/reserve/achats/${a.id}`, { ...corps, version: a.version })
        else await facture.envoyer(() => api.post<{ id: number }>('/api/vehicules/reserve/achats', corps))
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          {!a && <Choix libelle="Carburant" valeur={carburant} onChange={setCarburant} libelles={CARBURANTS_POMPE} />}
          <Champ libelle="Date" type="date" required max={aujourdhuiIso()} {...champ('date')} />
          <Champ libelle="Gallons" type="number" required min={0.01} step="0.01" {...champ('gallons')} />
          <Champ libelle="Montant payé (HTG)" type="number" required min={0.01} step="0.01" {...champ('montant')} />
          <Champ libelle="Fournisseur" maxLength={150} {...champ('fournisseur')} />
          <Champ libelle="Numéro de facture" maxLength={100} {...champ('facture')} />
          <Texte libelle="Observations" {...champ('observations')} />
          {!a && facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Compare ce qui est mesuré à ce que dit SIGA. */
function DialogueControle({ restes, onFermer, onFait }: { restes: SituationReserve['restes'] } & Suite) {
  const [carburant, setCarburant] = useState<CarburantPompe>(restes.find((r) => r.gallons > 0)?.carburant ?? 'DIESEL')
  const [mesure, setMesure] = useState('')
  const [observations, setObservations] = useState('')
  const ligne = restes.find((r) => r.carburant === carburant)
  const reste = ligne?.gallons ?? 0
  const n = nombre(mesure)
  const ecart = n == null || Number.isNaN(n) ? null : Math.round((n - reste) * 100) / 100
  // Même règle que le serveur : les écarts des 30 derniers jours s'additionnent.
  const cumul = Math.round(((ecart ?? 0) + (ligne?.ecarts ?? 0)) * 100) / 100
  const anormal = !!ecart && ligne?.accepte != null && Math.abs(cumul) > ligne.accepte && Math.sign(ecart) === Math.sign(cumul)
  return (
    <FormulaireDialogue
      titre="Contrôler la réserve"
      icone="carburant"
      teinte="ambre"
      intro="Mesurez ce qui est vraiment dans la réserve. SIGA garde l'écart et repart de votre mesure."
      onFermer={onFermer}
      envoyer={async () => {
        await api.post('/api/vehicules/reserve/controles', { date: aujourdhuiIso(), carburant, gallons: n, observations: texte(observations) })
        onFait()
      }}
    >
      <Choix libelle="Carburant" valeur={carburant} onChange={setCarburant} libelles={CARBURANTS_POMPE} />
      <Champ
        libelle="Gallons mesurés"
        type="number"
        required
        min={0}
        step="0.01"
        aide={`Selon SIGA : ${gallons(reste)}.`}
        valeur={mesure}
        onChange={setMesure}
      />
      <p role="status">
        {ecart != null && (ecart === 0 ? 'Aucun écart.' : ecart < 0 ? `Il manque ${gallons(-ecart)}.` : `Il y a ${gallons(ecart)} de plus.`)}
        {!!ecart && ligne?.accepte != null && !anormal && ` C'est dans l'écart accepté (${gallons(ligne.accepte) || '0 gal'} sur 30 jours).`}
      </p>
      {anormal && (
        <p className="alerte alerte-erreur" role="alert">
          Écart anormal : {gallons(Math.abs(cumul))} {cumul < 0 ? 'manquants' : 'en trop'} sur 30 jours, pour {gallons(ligne?.accepte ?? null) || '0 gal'} acceptés. Mesurez une
          deuxième fois. Si vous enregistrez, la logistique et le directeur administratif sont prévenus.
        </p>
      )}
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}
