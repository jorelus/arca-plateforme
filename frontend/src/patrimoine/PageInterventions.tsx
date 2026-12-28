import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from './DialoguesBien.tsx'
import { LIBELLES_DOMAINE, LIBELLES_STATUT_INTERVENTION, type Intervention, type StatutIntervention } from './types.ts'

/** File des demandes d'intervention du domaine géré (D-22) : prise en charge, résolution, annulation. */
export default function PageInterventions() {
  const [filtre, setFiltre] = useState<'A_TRAITER' | StatutIntervention>('A_TRAITER')
  const [version, setVersion] = useState(0)
  const requete = filtre === 'A_TRAITER' ? '' : `statut=${filtre}&`
  const { donnees, erreur } = useDonnees<Intervention[]>(`/api/patrimoine/interventions?${requete}v=${version}`)
  const [cloture, setCloture] = useState<{ intervention: Intervention; nature: 'resolution' | 'annulation' } | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  const recharger = () => setVersion((v) => v + 1)

  // Prend en charge une demande.
  const prendre = async (i: Intervention) => {
    setErreurAction(null)
    try {
      await api.post(`/api/patrimoine/interventions/${i.id}/prise-en-charge`)
      recharger()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Demandes d'intervention</h1>
      </div>
      <div className="filtres">
        <label>
          Afficher
          <select value={filtre} onChange={(e) => setFiltre(e.target.value as typeof filtre)}>
            <option value="A_TRAITER">À traiter</option>
            {(Object.keys(LIBELLES_STATUT_INTERVENTION) as StatutIntervention[]).map((s) => (
              <option key={s} value={s}>
                {LIBELLES_STATUT_INTERVENTION[s]}
              </option>
            ))}
          </select>
        </label>
      </div>
      {(erreur || erreurAction) && <p className="alerte alerte-erreur">{erreur ?? erreurAction}</p>}
      {donnees && donnees.length === 0 && <p className="discret">Aucune demande.</p>}
      {donnees && donnees.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Demandeur</th>
              <th>Objet</th>
              <th>Bien</th>
              <th>Domaine</th>
              <th>État</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {donnees.map((i) => (
              <tr key={i.id}>
                <td>{dateHeureFr(i.creeLe)}</td>
                <td>{i.demandeur}</td>
                <td>
                  {i.objet}
                  {i.urgente && <span className="pastille pastille-sensible">Urgent</span>}
                  {i.description && <div className="discret">{i.description}</div>}
                </td>
                <td>{i.bienId ? <Link to={`/patrimoine/biens/${i.bienId}`}>{i.bien}</Link> : '—'}</td>
                <td>{LIBELLES_DOMAINE[i.domaine]}</td>
                <td>
                  {LIBELLES_STATUT_INTERVENTION[i.statut]}
                  {i.prisEnChargePar && <div className="discret">{i.prisEnChargePar}</div>}
                  {i.resolution && <div className="discret">{i.resolution}</div>}
                </td>
                <td className="actions-ligne">
                  {i.statut === 'OUVERTE' && (
                    <button className="lien" onClick={() => prendre(i)}>
                      Prendre en charge
                    </button>
                  )}
                  {(i.statut === 'OUVERTE' || i.statut === 'EN_COURS') && (
                    <>
                      <button className="lien" onClick={() => setCloture({ intervention: i, nature: 'resolution' })}>
                        Résoudre
                      </button>
                      <button className="lien" onClick={() => setCloture({ intervention: i, nature: 'annulation' })}>
                        Annuler
                      </button>
                    </>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p className="aide">Le demandeur est prévenu de la prise en charge et de la suite donnée.</p>
      {cloture && (
        <DialogueCloture
          intervention={cloture.intervention}
          nature={cloture.nature}
          onFermer={() => setCloture(null)}
          onFait={() => {
            setCloture(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Clôture d'une demande : résolue ou annulée, avec une explication. */
function DialogueCloture({
  intervention,
  nature,
  onFermer,
  onFait,
}: {
  intervention: Intervention
  nature: 'resolution' | 'annulation'
  onFermer: () => void
  onFait: () => void
}) {
  const [texte, setTexte] = useState('')
  return (
    <FormulaireDialogue
      titre={nature === 'resolution' ? 'Résoudre la demande' : 'Annuler la demande'}
      libelleEnvoi={nature === 'resolution' ? 'Marquer résolue' : 'Annuler la demande'}
      onFermer={onFermer}
      icone={nature === 'resolution' ? 'valide' : 'alerte'}
      teinte={nature === 'resolution' ? 'vert' : 'brique'}
      intro={`« ${intervention.objet} », demandée par ${intervention.demandeur}.`}
      envoyer={async () => {
        await api.post(`/api/patrimoine/interventions/${intervention.id}/${nature}`, { texte: texte.trim() || null })
        onFait()
      }}
    >
      <p>{intervention.objet}</p>
      <label>
        {nature === 'resolution' ? 'Ce qui a été fait' : "Motif de l'annulation"}
        <textarea value={texte} required onChange={(e) => setTexte(e.target.value)} />
      </label>
    </FormulaireDialogue>
  )
}
