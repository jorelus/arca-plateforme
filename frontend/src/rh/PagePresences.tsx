import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import RechercheAgent from '../composants/RechercheAgent.tsx'
import { correspond } from '../composants/recherche.ts'
import ChoixEntite from './ChoixEntite.tsx'
import { heure, moisCourant } from './outils.ts'
import { LIBELLES_PRESENCE, type EntiteVue, type LignePresence, type RecapPresence, type StatutPresence } from './types.ts'

const STATUTS = Object.keys(LIBELLES_PRESENCE) as StatutPresence[]

/** Présences et absences (RH-03) : feuille du jour, import de la pointeuse, récapitulatif du mois. */
export default function PagePresences() {
  const [params, setParams] = useSearchParams()
  const onglet = params.get('onglet') === 'mois' ? 'mois' : 'jour'
  const directionId = params.get('directionId') ?? ''
  const [recherche, setRecherche] = useState('')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')

  const changer = (cle: string, valeur: string) => {
    const p = new URLSearchParams(params)
    if (valeur) p.set(cle, valeur)
    else p.delete(cle)
    setParams(p)
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Présences</h1>
      </div>
      <div className="barre-actions" role="tablist">
        <button role="tab" aria-selected={onglet === 'jour'} className={onglet === 'jour' ? '' : 'secondaire'} onClick={() => changer('onglet', '')}>
          Feuille du jour
        </button>
        <button role="tab" aria-selected={onglet === 'mois'} className={onglet === 'mois' ? '' : 'secondaire'} onClick={() => changer('onglet', 'mois')}>
          Récapitulatif du mois
        </button>
      </div>
      <div className="filtres">
        {entites && (
          <ChoixEntite
            libelle="Entité"
            entites={entites}
            valeur={directionId ? Number(directionId) : null}
            onChange={(id) => changer('directionId', id === null ? '' : String(id))}
            videAutorise
            libelleVide="Toutes celles que je vois"
          />
        )}
        <RechercheAgent valeur={recherche} onChange={setRecherche} />
      </div>
      {onglet === 'jour' ? <FeuilleDuJour directionId={directionId} recherche={recherche} /> : <Recapitulatif directionId={directionId} recherche={recherche} />}
    </section>
  )
}

type Ligne = { statut: StatutPresence | ''; heureArrivee: string; heureDepart: string; motif: string }

/** Feuille de présence d'un jour, avec l'import de la pointeuse. */
function FeuilleDuJour({ directionId, recherche }: { directionId: string; recherche: string }) {
  const { aPermission } = useAuth()
  const saisir = aPermission('RH_PRESENCE_SAISIR')
  const [date, setDate] = useState(aujourdhuiIso)
  const filtre = directionId ? `&directionId=${directionId}` : ''
  const { donnees, erreur, recharger } = useDonnees<LignePresence[]>(`/api/rh/presences?date=${date}${filtre}`)
  const [message, setMessage] = useState<string | null>(null)
  const [import_, setImport] = useState(false)

  return (
    <>
      <div className="filtres">
        <label>
          Date
          <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        </label>
        {saisir && (
          <div className="barre-actions">
            <button className="secondaire" onClick={() => setImport(true)}>
              Importer la pointeuse
            </button>
          </div>
        )}
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {message && <p className="alerte alerte-info">{message}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucun agent en activité.</p>}
      {donnees && donnees.length > 0 && (
        // La feuille repart des données reçues à chaque chargement.
        <Feuille
          key={JSON.stringify(donnees)}
          date={date}
          lignes={donnees}
          recherche={recherche}
          saisir={saisir}
          onEnregistre={(texte) => {
            setMessage(texte)
            recharger()
          }}
        />
      )}
      {import_ && (
        <ImportPointeuse
          onFermer={() => setImport(false)}
          onFait={(texte) => {
            setImport(false)
            setMessage(texte)
            recharger()
          }}
        />
      )}
    </>
  )
}

/** Tableau de saisie ; un agent en congé n'est pas à remplir. */
function Feuille({
  date,
  lignes,
  recherche,
  saisir,
  onEnregistre,
}: {
  date: string
  lignes: LignePresence[]
  recherche: string
  saisir: boolean
  onEnregistre: (message: string) => void
}) {
  const [saisies, setSaisies] = useState<Record<number, Ligne>>(() =>
    Object.fromEntries(
      lignes.map((l) => [
        l.agentId,
        {
          statut: l.presence?.statut ?? '',
          heureArrivee: heure(l.presence?.heureArrivee),
          heureDepart: heure(l.presence?.heureDepart),
          motif: l.presence?.motif ?? '',
        },
      ]),
    ),
  )
  const [echec, setEchec] = useState<string | null>(null)
  // La recherche réduit l'affichage seulement : l'enregistrement garde toute la feuille.
  const visibles = lignes.filter((l) => correspond(recherche, l.nom, l.prenom, l.matricule))

  const modifier = (agentId: number, champ: keyof Ligne, valeur: string) =>
    setSaisies((s) => ({ ...s, [agentId]: { ...s[agentId], [champ]: valeur } }))

  // Envoie les seules lignes remplies.
  const enregistrer = async () => {
    setEchec(null)
    const envoi = lignes
      .filter((l) => !l.conge && saisies[l.agentId].statut !== '')
      .map((l) => {
        const s = saisies[l.agentId]
        return {
          agentId: l.agentId,
          statut: s.statut,
          heureArrivee: s.heureArrivee || null,
          heureDepart: s.heureDepart || null,
          motif: s.motif || null,
        }
      })
    try {
      const r = await api.put<{ enregistrees: number }>('/api/rh/presences', { date, lignes: envoi })
      onEnregistre(`${r.enregistrees} ligne${r.enregistrees > 1 ? 's' : ''} enregistrée${r.enregistrees > 1 ? 's' : ''}.`)
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  return (
    <>
      {echec && (
        <p className="alerte alerte-erreur" role="alert">
          {echec}
        </p>
      )}
      <table className="tableau">
        <thead>
          <tr>
            <th>Agent</th>
            <th>Situation</th>
            <th>Arrivée</th>
            <th>Départ</th>
            <th>Motif</th>
          </tr>
        </thead>
        <tbody>
          {visibles.map((l) => {
            const s = saisies[l.agentId]
            const nom = `${l.nom} ${l.prenom}`
            return (
              <tr key={l.agentId}>
                <td>
                  {nom}
                  <div className="discret">
                    {l.matricule}
                    {l.presence?.source === 'POINTEUSE' && ' · pointeuse'}
                  </div>
                </td>
                {l.conge ? (
                  <td colSpan={4}>En congé ({l.conge})</td>
                ) : saisir ? (
                  <>
                    <td>
                      <select aria-label={`Situation de ${nom}`} value={s.statut} onChange={(e) => modifier(l.agentId, 'statut', e.target.value)}>
                        <option value="">Non renseigné</option>
                        {STATUTS.map((v) => (
                          <option key={v} value={v}>
                            {LIBELLES_PRESENCE[v]}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <input type="time" aria-label={`Arrivée de ${nom}`} value={s.heureArrivee} onChange={(e) => modifier(l.agentId, 'heureArrivee', e.target.value)} />
                    </td>
                    <td>
                      <input type="time" aria-label={`Départ de ${nom}`} value={s.heureDepart} onChange={(e) => modifier(l.agentId, 'heureDepart', e.target.value)} />
                    </td>
                    <td>
                      <input aria-label={`Motif pour ${nom}`} value={s.motif} onChange={(e) => modifier(l.agentId, 'motif', e.target.value)} maxLength={300} />
                    </td>
                  </>
                ) : (
                  <>
                    <td>{l.presence ? LIBELLES_PRESENCE[l.presence.statut] : <span className="discret">Non renseigné</span>}</td>
                    <td>{heure(l.presence?.heureArrivee)}</td>
                    <td>{heure(l.presence?.heureDepart)}</td>
                    <td>{l.presence?.motif}</td>
                  </>
                )}
              </tr>
            )
          })}
        </tbody>
      </table>
      {visibles.length === 0 && <p className="discret">Aucun agent pour « {recherche.trim()} ».</p>}
      {saisir && (
        <div className="actions">
          <button onClick={enregistrer}>Enregistrer la feuille du {dateFr(date)}</button>
        </div>
      )}
    </>
  )
}

/** Import du fichier de la pointeuse. */
function ImportPointeuse({ onFermer, onFait }: { onFermer: () => void; onFait: (message: string) => void }) {
  const [fichier, setFichier] = useState<File | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const importer = async () => {
    if (!fichier) return
    try {
      const r = await api.televerser<{ creees: number; modifiees: number }>('/api/rh/presences/import', fichier)
      onFait(`Import terminé : ${r.creees} présence(s) créée(s), ${r.modifiees} modifiée(s).`)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Importer le fichier de la pointeuse" onFermer={onFermer}>
      <Intro icone="horloge" teinte="sarcelle" titre="Fichier CSV, une ligne par pointage">
        <code>matricule;date;arrivée;départ</code> (date AAAA-MM-JJ, heures HH:MM). Un fichier qui contient une seule
        erreur n'est pas importé : les erreurs sont listées avec leur ligne.
      </Intro>
      <label>
        Fichier
        <input type="file" accept=".csv,text/csv" onChange={(e) => setFichier(e.target.files?.[0] ?? null)} />
      </label>
      {erreur && (
        <p className="alerte alerte-erreur detail-json" role="alert">
          {erreur}
        </p>
      )}
      <div className="actions">
        <button className="secondaire" onClick={onFermer}>
          Annuler
        </button>
        <button disabled={!fichier} onClick={importer}>
          Importer
        </button>
      </div>
    </Dialogue>
  )
}

/** Récapitulatif mensuel des présences, par agent. */
function Recapitulatif({ directionId, recherche }: { directionId: string; recherche: string }) {
  const [mois, setMois] = useState(moisCourant)
  const filtre = directionId ? `&directionId=${directionId}` : ''
  const { donnees, erreur } = useDonnees<RecapPresence[]>(`/api/rh/presences/recapitulatif?mois=${mois}${filtre}`)
  const visibles = donnees?.filter((r) => correspond(recherche, r.nom, r.prenom, r.matricule)) ?? []
  return (
    <>
      <div className="filtres">
        <label>
          Mois
          <input type="month" value={mois} onChange={(e) => setMois(e.target.value)} />
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && visibles.length === 0 && (
        <p className="discret">{donnees.length > 0 ? `Aucun agent pour « ${recherche.trim()} ».` : 'Aucun agent.'}</p>
      )}
      {visibles.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Agent</th>
              <th>Jours ouvrables</th>
              <th>Présent</th>
              <th>Retards</th>
              <th>Absences justifiées</th>
              <th>Absences non justifiées</th>
              <th>Mission / formation</th>
              <th>Congé</th>
              <th>Non renseignés</th>
            </tr>
          </thead>
          <tbody>
            {visibles.map((r) => (
              <tr key={r.agentId}>
                <td>
                  {r.nom} {r.prenom}
                  <div className="discret">{r.matricule}</div>
                </td>
                <td>{r.joursOuvrables}</td>
                <td>{r.jours.PRESENT ?? 0}</td>
                <td>{r.jours.RETARD ?? 0}</td>
                <td>{r.jours.ABSENCE_JUSTIFIEE ?? 0}</td>
                <td>{r.jours.ABSENCE_NON_JUSTIFIEE ?? 0}</td>
                <td>{(r.jours.MISSION ?? 0) + (r.jours.FORMATION ?? 0)}</td>
                <td>{r.joursConge}</td>
                <td>{r.nonRenseignes}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}
