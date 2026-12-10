import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import type { EtapeVue, FerieVue, TypeConge } from './types.ts'

const NATURES = { AVIS: 'Avis', CONTROLE: 'Contrôle', DECISION: 'Décision' }
const PORTEES = { SERVICE: 'Chef du service', DIRECTION: 'Directeur', ARCA: "Toute l'ARCA" }

/** Paramètres des congés (DRH) : types et droits annuels, jours fériés, étapes du circuit. */
export default function PageParametresConges() {
  const [annee, setAnnee] = useState(() => new Date().getFullYear())
  const types = useDonnees<TypeConge[]>('/api/rh/conges/types')
  const feries = useDonnees<FerieVue[]>(`/api/rh/conges/jours-feries?annee=${annee}`)
  const circuit = useDonnees<EtapeVue[]>('/api/rh/conges/circuit')
  const [edition, setEdition] = useState<TypeConge | null>(null)
  const [libelle, setLibelle] = useState('')
  const [date, setDate] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)

  const agir = async (appel: () => Promise<unknown>, apres: () => void) => {
    setErreur(null)
    try {
      await appel()
      apres()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  const ajouterFerie = (e: FormEvent) => {
    e.preventDefault()
    agir(
      () => api.post('/api/rh/conges/jours-feries', { date, libelle }),
      () => {
        setDate('')
        setLibelle('')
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

      <h2>Types de congé</h2>
      <table className="tableau">
        <thead>
          <tr>
            <th>Type</th>
            <th>Décompté du solde</th>
            <th>Jours par exercice</th>
            <th>Justificatif</th>
            <th>Actif</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {types.donnees?.map((t) => (
            <tr key={t.id} className={t.actif ? '' : 'retiree'}>
              <td>{t.libelle}</td>
              <td>{t.decompteSolde ? 'Oui' : 'Non'}</td>
              <td>{t.joursParExercice ?? '—'}</td>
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
            <tr key={f.id}>
              <td>{dateFr(f.date)}</td>
              <td>{f.libelle}</td>
              <td>
                <button className="lien" onClick={() => agir(() => api.supprimer(`/api/rh/conges/jours-feries/${f.id}`), feries.recharger)}>
                  Retirer
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <form className="filtres" onSubmit={ajouterFerie}>
        <label>
          Date
          <input type="date" required value={date} onChange={(e) => setDate(e.target.value)} />
        </label>
        <label>
          Fête
          <input required value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={100} />
        </label>
        <button type="submit">Ajouter le jour férié</button>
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
    </section>
  )
}

function EditionType({ type, onFermer, onFait }: { type: TypeConge; onFermer: () => void; onFait: () => void }) {
  const [libelle, setLibelle] = useState(type.libelle)
  const [jours, setJours] = useState(type.joursParExercice === null ? '' : String(type.joursParExercice))
  const [justificatif, setJustificatif] = useState(type.justificatifRequis)
  const [actif, setActif] = useState(type.actif)
  const [erreur, setErreur] = useState<string | null>(null)
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.put(`/api/rh/conges/types/${type.id}`, {
        libelle,
        joursParExercice: jours === '' ? null : Number(jours),
        justificatifRequis: justificatif,
        actif,
      })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={`Type « ${type.libelle} »`} onFermer={onFermer}>
      <form onSubmit={enregistrer}>
        <label>
          Libellé
          <input required value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={100} />
        </label>
        {type.decompteSolde && (
          <label>
            Jours ouvrables acquis par exercice
            <input type="number" min={0} required value={jours} onChange={(e) => setJours(e.target.value)} />
          </label>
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
