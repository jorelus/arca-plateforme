import { useState } from 'react'
import { api } from '../api/client.ts'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import ReceptionObjet from '../composants/ReceptionObjet.tsx'
import { useReceptions } from '../composants/receptions.ts'
import { FormulaireDialogue } from './DialoguesBien.tsx'
import {
  LIBELLES_DOMAINE,
  LIBELLES_STATUT_BIEN,
  LIBELLES_STATUT_INTERVENTION,
  type BienConfie,
  type Domaine,
  type Intervention,
} from './types.ts'

/** Biens confiés à l'agent (RG-25) et ses demandes d'intervention (D-22) : ouvert à tous. */
export default function PageMesBiens() {
  const [version, setVersion] = useState(0)
  const { donnees: biens, erreur } = useDonnees<BienConfie[]>('/api/patrimoine/mes-biens')
  const { donnees: demandes } = useDonnees<Intervention[]>(`/api/patrimoine/mes-interventions?v=${version}`)
  const receptions = useReceptions('affectations', biens?.map((b) => b.affectationId))
  const [demande, setDemande] = useState<{ bien: BienConfie | null } | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  return (
    <section>
      <div className="titre-page">
        <h1>Mes biens</h1>
        <button onClick={() => setDemande({ bien: null })}>Signaler un problème</button>
      </div>
      {message && <p className="alerte alerte-info">{message}</p>}
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {biens && biens.length === 0 && <p className="discret">Aucun bien ne vous est confié.</p>}
      {biens && biens.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>N° d'inventaire</th>
              <th>Désignation</th>
              <th>Catégorie</th>
              <th>N° de série</th>
              <th>Depuis le</th>
              <th>État</th>
              <th>Réception</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {biens.map((b) => (
              <tr key={b.id}>
                <td>{b.numeroInventaire}</td>
                <td>{b.libelle}</td>
                <td>{b.categorie}</td>
                <td>{b.numeroSerie}</td>
                <td>{dateFr(b.depuis)}</td>
                <td>{LIBELLES_STATUT_BIEN[b.statut]}</td>
                <td>
                  <ReceptionObjet objet="affectations" etat={receptions.etat(b.affectationId)} onFait={receptions.recharger} />
                </td>
                <td>
                  <button className="lien" onClick={() => setDemande({ bien: b })}>
                    Signaler un problème
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p className="aide">Vous devez rendre ces biens avant votre départ de l'ARCA.</p>

      <h2>Mes demandes d'intervention</h2>
      {demandes && demandes.length === 0 && <p className="discret">Aucune demande.</p>}
      {demandes && demandes.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Objet</th>
              <th>Bien</th>
              <th>État</th>
              <th>Suite donnée</th>
            </tr>
          </thead>
          <tbody>
            {demandes.map((i) => (
              <tr key={i.id}>
                <td>{dateHeureFr(i.creeLe)}</td>
                <td>
                  {i.objet}
                  {i.urgente && <span className="pastille pastille-sensible">Urgent</span>}
                </td>
                <td>{i.bien}</td>
                <td>{LIBELLES_STATUT_INTERVENTION[i.statut]}</td>
                <td>{i.resolution ?? (i.prisEnChargePar ? `Prise en charge par ${i.prisEnChargePar}` : '')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {demande && (
        <DialogueDemande
          bien={demande.bien}
          onFermer={() => setDemande(null)}
          onFait={() => {
            setDemande(null)
            setVersion((v) => v + 1)
            setMessage('Demande envoyée. Le service concerné est prévenu.')
          }}
        />
      )}
    </section>
  )
}

/** Demande d'intervention, sur un bien confié à l'agent ou sans bien précis. */
function DialogueDemande({ bien, onFermer, onFait }: { bien: BienConfie | null; onFermer: () => void; onFait: () => void }) {
  const [domaine, setDomaine] = useState<Domaine>('INFORMATIQUE')
  const [objet, setObjet] = useState('')
  const [description, setDescription] = useState('')
  const [urgente, setUrgente] = useState(false)
  return (
    <FormulaireDialogue
      titre={bien ? `Problème sur ${bien.numeroInventaire}` : "Demande d'intervention"}
      libelleEnvoi="Envoyer la demande"
      onFermer={onFermer}
      icone="alerte"
      teinte="brique"
      intro="Décrivez le problème : le service informatique reçoit la demande et vous tient informé."
      envoyer={async () => {
        await api.post('/api/patrimoine/interventions', {
          bienId: bien?.id ?? null,
          domaine: bien ? null : domaine,
          objet: objet.trim(),
          description: description.trim() || null,
          urgente,
        })
        onFait()
      }}
    >
      {bien ? (
        <p>
          {bien.libelle} ({bien.categorie})
        </p>
      ) : (
        <label>
          Service concerné
          <select value={domaine} onChange={(e) => setDomaine(e.target.value as Domaine)}>
            {(Object.keys(LIBELLES_DOMAINE) as Domaine[]).map((d) => (
              <option key={d} value={d}>
                {LIBELLES_DOMAINE[d]}
              </option>
            ))}
          </select>
        </label>
      )}
      <label>
        Objet
        <input value={objet} required maxLength={150} onChange={(e) => setObjet(e.target.value)} />
      </label>
      <label>
        Description
        <textarea value={description} onChange={(e) => setDescription(e.target.value)} />
      </label>
      <label className="case">
        <input type="checkbox" checked={urgente} onChange={(e) => setUrgente(e.target.checked)} />
        Urgent (le travail est bloqué)
      </label>
    </FormulaireDialogue>
  )
}
