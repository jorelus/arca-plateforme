import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { LIBELLES_STATUT_EMPLOI, type DroitVue, type EtapeVue, type FerieVue, type StatutEmploi, type TypeConge } from './types.ts'

const NATURES = { AVIS: 'Avis', CONTROLE: 'Contrôle', DECISION: 'Décision' }
const PORTEES = { SERVICE: 'Chef du service', DIRECTION: 'Directeur', ARCA: "Toute l'ARCA" }

/** Paramètres des congés (DRH) : types et droits annuels, jours fériés, étapes du circuit. */
export default function PageParametresConges() {
  const supprimer = useAuth().aPermission('RH_DOSSIER_SUPPRIMER')
  const [annee, setAnnee] = useState(() => new Date().getFullYear())
  const types = useDonnees<TypeConge[]>('/api/rh/conges/types')
  const feries = useDonnees<FerieVue[]>(`/api/rh/conges/jours-feries?annee=${annee}`)
  const circuit = useDonnees<EtapeVue[]>('/api/rh/conges/circuit')
  const droits = useDonnees<DroitVue[]>('/api/rh/conges/droits')
  const [edition, setEdition] = useState<TypeConge | null>(null)
  const [creation, setCreation] = useState(false)
  const [libelle, setLibelle] = useState('')
  const [date, setDate] = useState('')
  const [ferieModifie, setFerieModifie] = useState<FerieVue | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  // Exécute une action, puis la suite prévue si elle réussit.
  const agir = async (appel: () => Promise<unknown>, apres: () => void) => {
    setErreur(null)
    try {
      await appel()
      apres()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  const viderFerie = () => {
    setFerieModifie(null)
    setDate('')
    setLibelle('')
  }

  const enregistrerFerie = (e: FormEvent) => {
    e.preventDefault()
    agir(
      () =>
        ferieModifie
          ? api.put(`/api/rh/conges/jours-feries/${ferieModifie.id}`, { date, libelle })
          : api.post('/api/rh/conges/jours-feries', { date, libelle }),
      () => {
        viderFerie()
        feries.recharger()
      },
    )
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Paramètres des congés</h1>
      </div>
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}

      <div className="titre-page">
        <h2>Types de congé</h2>
        <button className="secondaire" onClick={() => setCreation(true)}>
          Nouveau type de congé
        </button>
      </div>
      <table className="tableau">
        <thead>
          <tr>
            <th>Type</th>
            <th>Décompté du solde</th>
            <th>Plafond</th>
            <th>Justificatif</th>
            <th>Actif</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {types.donnees?.map((t) => (
            <tr key={t.id} className={t.actif ? '' : 'retiree'}>
              <td>{t.libelle}</td>
              <td>{t.decompteSolde ? 'Oui' : t.imputeSur ? `Sur le ${t.imputeSur.toLowerCase()}` : 'Non'}</td>
              <td>
                {t.plafondJours === null ? '—' : `${t.plafondJours} jours ${t.plafondParExercice ? 'par exercice' : 'par demande'}`}
              </td>
              <td>{t.justificatifRequis ? 'Requis' : 'Non'}</td>
              <td>{t.actif ? 'Oui' : 'Non'}</td>
              <td>
                <button className="lien" onClick={() => setEdition(t)}>
                  Modifier
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <h2>Droits au congé annuel</h2>
      <p className="aide">
        Jours ouvrables acquis par exercice, selon le statut et les années de service accomplies au début de
        l'exercice (statut de la fonction publique, art. 110). La DRH peut encore ajuster le droit d'un agent dans
        son dossier.
      </p>
      {types.donnees && droits.donnees && (
        <EchelleDroits supprimer={supprimer}
          types={types.donnees.filter((t) => t.decompteSolde)}
          droits={droits.donnees}
          onModifie={droits.recharger}
          onErreur={setErreur}
        />
      )}

      <h2>Circuit d'une demande</h2>
      <p className="aide">
        Une étape d'avis sans titulaire, ou dont le titulaire est le demandeur, est passée automatiquement. Le contrôle
        de la DRH et la décision de la DG restent toujours actifs.
      </p>
      <table className="tableau">
        <thead>
          <tr>
            <th>Ordre</th>
            <th>Étape</th>
            <th>Nature</th>
            <th>Qui</th>
            <th>Active</th>
          </tr>
        </thead>
        <tbody>
          {circuit.donnees?.map((e) => (
            <tr key={e.id} className={e.actif ? '' : 'retiree'}>
              <td>{e.ordre}</td>
              <td>{e.libelle}</td>
              <td>{NATURES[e.nature]}</td>
              <td>{PORTEES[e.portee]}</td>
              <td>
                <label className="case">
                  <input
                    type="checkbox"
                    aria-label={`${e.libelle} active`}
                    checked={e.actif}
                    disabled={e.nature !== 'AVIS'}
                    onChange={() => agir(() => api.put(`/api/rh/conges/circuit/${e.id}`, { actif: !e.actif }), circuit.recharger)}
                  />
                  {e.actif ? 'Oui' : 'Non'}
                </label>
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <h2>Jours fériés</h2>
      <div className="filtres">
        <label>
          Année
          <input type="number" value={annee} onChange={(e) => setAnnee(Number(e.target.value))} />
        </label>
      </div>
      <table className="tableau">
        <thead>
          <tr>
            <th>Date</th>
            <th>Fête</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {feries.donnees?.map((f) => (
            <tr key={f.id} className={ferieModifie?.id === f.id ? 'selectionnee' : ''}>
              <td>{dateFr(f.date)}</td>
              <td>{f.libelle}</td>
              <td>
                <button
                  className="lien"
                  aria-label={`Modifier ${f.libelle}`}
                  onClick={() => {
                    setFerieModifie(f)
                    setDate(f.date)
                    setLibelle(f.libelle)
                  }}
                >
                  Modifier
                </button>{' '}
                {supprimer && (
                  <button className="lien" onClick={() => agir(() => api.supprimer(`/api/rh/conges/jours-feries/${f.id}`), feries.recharger)}>
                    Retirer
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <form className="filtres" onSubmit={enregistrerFerie} aria-label={ferieModifie ? 'Modifier le jour férié' : 'Ajouter un jour férié'}>
        <label>
          Date
          <input type="date" required value={date} onChange={(e) => setDate(e.target.value)} />
        </label>
        <label>
          Fête
          <input required value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={100} />
        </label>
        <button type="submit">{ferieModifie ? 'Enregistrer la modification' : 'Ajouter le jour férié'}</button>
        {ferieModifie && (
          <button type="button" className="secondaire" onClick={viderFerie}>
            Annuler
          </button>
        )}
      </form>

      {edition && (
        <EditionType
          type={edition}
          onFermer={() => setEdition(null)}
          onFait={() => {
            setEdition(null)
            types.recharger()
          }}
        />
      )}
      {creation && (
        <EditionType
          onFermer={() => setCreation(false)}
          onFait={() => {
            setCreation(false)
            types.recharger()
          }}
        />
      )}
    </section>
  )
}

/** Modifie un type, ou en crée un sans « type » : un nouveau type ne se déduit d'aucun solde. */
function EditionType({ type, onFermer, onFait }: { type?: TypeConge; onFermer: () => void; onFait: () => void }) {
  const [libelle, setLibelle] = useState(type?.libelle ?? '')
  const [jours, setJours] = useState(type?.joursParExercice == null ? '' : String(type.joursParExercice))
  const [justificatif, setJustificatif] = useState(type?.justificatifRequis ?? false)
  const [actif, setActif] = useState(type?.actif ?? true)
  const [plafond, setPlafond] = useState(type?.plafondJours == null ? '' : String(type.plafondJours))
  const [parExercice, setParExercice] = useState(type?.plafondParExercice ?? false)
  const [erreur, setErreur] = useState<string | null>(null)
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      const corps = {
        libelle,
        joursParExercice: jours === '' ? null : Number(jours),
        justificatifRequis: justificatif,
        actif,
        plafondJours: plafond === '' ? null : Number(plafond),
        plafondParExercice: parExercice,
      }
      if (type) await api.put(`/api/rh/conges/types/${type.id}`, corps)
      else await api.post('/api/rh/conges/types', corps)
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={type ? `Type « ${type.libelle} »` : 'Nouveau type de congé'} onFermer={onFermer}>
      <form onSubmit={enregistrer}>
        <Intro icone="plage" teinte="vert">
          Le type de congé et ses règles : jours acquis, plafond, justificatif, proposé ou non aux agents.
        </Intro>
        <label>
          Libellé
          <input required value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={100} />
        </label>
        {type?.decompteSolde && (
          <label>
            Jours ouvrables acquis par exercice
            <input type="number" min={0} required value={jours} onChange={(e) => setJours(e.target.value)} />
          </label>
        )}
        {!type?.decompteSolde && (
          <>
            <label>
              Plafond en jours ouvrables (vide : aucun)
              <input type="number" min={1} value={plafond} onChange={(e) => setPlafond(e.target.value)} />
            </label>
            {plafond !== '' && (
              <label className="case">
                <input type="checkbox" checked={parExercice} onChange={(e) => setParExercice(e.target.checked)} />
                Plafond par exercice (sinon par demande)
              </label>
            )}
          </>
        )}
        <label className="case">
          <input type="checkbox" checked={justificatif} onChange={(e) => setJustificatif(e.target.checked)} />
          Justificatif requis
        </label>
        <label className="case">
          <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
          Proposé aux agents
        </label>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Échelle des droits annuels, selon le statut d'emploi et les années de service. */
function EchelleDroits({
  types,
  droits,
  supprimer,
  onModifie,
  onErreur,
}: {
  types: TypeConge[]
  droits: DroitVue[]
  supprimer: boolean
  onModifie: () => void
  onErreur: (e: string | null) => void
}) {
  const [typeId, setTypeId] = useState(types[0]?.id ?? 0)
  const [statut, setStatut] = useState<StatutEmploi>('FONCTIONNAIRE')
  const [anneesMin, setAnneesMin] = useState('0')
  const [jours, setJours] = useState('')
  const [modifie, setModifie] = useState<DroitVue | null>(null)
  const libelleType = (id: number) => types.find((t) => t.id === id)?.libelle ?? ''

  const vider = () => {
    setModifie(null)
    setAnneesMin('0')
    setJours('')
  }

  const agir = async (appel: () => Promise<unknown>) => {
    onErreur(null)
    try {
      await appel()
      vider()
      onModifie()
    } catch (ex) {
      onErreur(messageErreur(ex))
    }
  }

  return (
    <>
      <table className="tableau">
        <thead>
          <tr>
            <th>Type</th>
            <th>Statut</th>
            <th>À partir de</th>
            <th>Jours par exercice</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {droits.map((d) => (
            <tr key={d.id} className={modifie?.id === d.id ? 'selectionnee' : ''}>
              <td>{libelleType(d.typeId)}</td>
              <td>{LIBELLES_STATUT_EMPLOI[d.statutEmploi]}</td>
              <td>{d.anneesMin === 0 ? "l'entrée" : `${d.anneesMin} ans de service`}</td>
              <td>{d.jours}</td>
              <td>
                <button
                  className="lien"
                  aria-label={`Modifier la ligne ${LIBELLES_STATUT_EMPLOI[d.statutEmploi]} à partir de ${d.anneesMin} ans`}
                  onClick={() => {
                    setModifie(d)
                    setTypeId(d.typeId)
                    setStatut(d.statutEmploi)
                    setAnneesMin(String(d.anneesMin))
                    setJours(String(d.jours))
                  }}
                >
                  Modifier
                </button>{' '}
                {supprimer && (
                  <button className="lien" onClick={() => agir(() => api.supprimer(`/api/rh/conges/droits/${d.id}`))}>
                    Retirer
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <form
        className="filtres"
        onSubmit={(e) => {
          e.preventDefault()
          const corps = { typeId, statutEmploi: statut, anneesMin: Number(anneesMin), jours: Number(jours) }
          agir(() => api.put(modifie ? `/api/rh/conges/droits/${modifie.id}` : '/api/rh/conges/droits', corps))
        }}
      >
        {types.length > 1 && (
          <label>
            Type
            <select value={typeId} disabled={modifie !== null} onChange={(e) => setTypeId(Number(e.target.value))}>
              {types.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.libelle}
                </option>
              ))}
            </select>
          </label>
        )}
        <label>
          Statut
          <select value={statut} onChange={(e) => setStatut(e.target.value as StatutEmploi)}>
            {(Object.keys(LIBELLES_STATUT_EMPLOI) as StatutEmploi[]).map((s) => (
              <option key={s} value={s}>
                {LIBELLES_STATUT_EMPLOI[s]}
              </option>
            ))}
          </select>
        </label>
        <label>
          À partir de (années de service)
          <input type="number" min={0} required value={anneesMin} onChange={(e) => setAnneesMin(e.target.value)} />
        </label>
        <label>
          Jours
          <input type="number" min={0} required value={jours} onChange={(e) => setJours(e.target.value)} />
        </label>
        <button type="submit">{modifie ? 'Enregistrer la modification' : 'Enregistrer la ligne'}</button>
        {modifie && (
          <button type="button" className="secondaire" onClick={vider}>
            Annuler
          </button>
        )}
      </form>
    </>
  )
}
