import { useState } from 'react'
import { Link } from 'react-router-dom'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { useAccesVehicules } from './acces.ts'
import { DialogueSignalement } from './DialogueSignalement.tsx'
import { DialogueControleDepart } from './ControleVehicule.tsx'
import DialogueRetour from './DialogueRetour.tsx'
import { DialogueIncident, TableauIncidents } from './Incidents.tsx'
import { DialogueDemandeReparation } from './DialoguesReparation.tsx'
import { DialogueReleve } from './DialoguesVehicule.tsx'
import { dateHeure, km } from './formats.ts'
import { PastillePermis } from './Pastilles.tsx'
import type { Incident, MesVehicules, Permis } from './types.ts'

/** Ouvert à tous : les missions que l'agent conduit et les véhicules qui lui sont affectés (D-48). */
export default function PageMesMissions() {
  const { donnees, erreur, recharger } = useDonnees<MesVehicules>('/api/vehicules/mes-vehicules')
  // La logistique et son directeur choisissent le chauffeur ; pour les autres, c'est celui qui déclare.
  const { gerer, declarer = gerer } = useAccesVehicules()
  const [controle, setControle] = useState<MesVehicules['missions'][number] | null>(null)
  const [retour, setRetour] = useState<MesVehicules['missions'][number] | null>(null)
  const [releve, setReleve] = useState<MesVehicules['vehicules'][number] | null>(null)
  const [probleme, setProbleme] = useState<{ id: number; libelle: string } | null>(null)
  const [incident, setIncident] = useState<{ id: number; libelle: string } | null>(null)
  const [reparation, setReparation] = useState<{ id: number; libelle: string } | null>(null)
  const { donnees: declares, recharger: rechargerDeclares } = useDonnees<Incident[]>('/api/vehicules/mes-incidents')
  const { donnees: permis } = useDonnees<Permis[]>('/api/vehicules/mon-permis')
  // Ferme les fenêtres et relit les listes.
  const fait = () => {
    setIncident(null)
    rechargerDeclares()
    setProbleme(null)
    setControle(null)
    setRetour(null)
    setReleve(null)
    recharger()
  }
  return (
    <section>
      <h1>Mes missions et mon véhicule</h1>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {permis?.map((p) => (
        <p key={p.id}>
          Mon permis de conduire {p.etat === 'DEPASSEE' ? 'a expiré' : 'expire'} le {dateFr(p.dateExpiration)}. <PastillePermis etat={p.etat} />
        </p>
      ))}
      <h2>Missions que je conduis</h2>
      {donnees?.missions.length === 0 && <p className="discret">Aucune mission ne vous est confiée.</p>}
      {donnees && donnees.missions.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Destination</th>
              <th>Départ</th>
              <th>Retour prévu</th>
              <th>Véhicule</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {donnees.missions.map((m) => (
              <tr key={m.demande.id}>
                <td>
                  <Link to={`/vehicules/demandes/${m.demande.id}`}>{m.demande.destination}</Link>
                  <div className="discret">{m.demande.direction}</div>
                </td>
                <td>{dateHeure(m.demande.depart)}</td>
                <td>{dateHeure(m.demande.retour)}</td>
                <td>{m.demande.vehicule}</td>
                <td>
                  {m.controler && (
                    <button className={m.retour ? 'secondaire' : ''} onClick={() => setControle(m)}>
                      Contrôler avant le départ
                    </button>
                  )}{' '}
                  {m.retour && <button onClick={() => setRetour(m)}>Enregistrer le retour</button>}{' '}
                  {m.vehiculeId != null && (
                    <>
                      <button className="secondaire" onClick={() => setProbleme({ id: m.vehiculeId!, libelle: m.demande.vehicule ?? '' })}>
                        Signaler un problème
                      </button>{' '}
                      <button className="secondaire" onClick={() => setIncident({ id: m.vehiculeId!, libelle: m.demande.vehicule ?? '' })}>
                        Accident ou panne
                      </button>{' '}
                      <button className="secondaire" onClick={() => setReparation({ id: m.vehiculeId!, libelle: m.demande.vehicule ?? '' })}>
                        Demander une réparation
                      </button>
                    </>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <h2>Véhicule qui m'est affecté</h2>
      <p className="aide">Relevez le compteur au moins une fois par mois.</p>
      {donnees?.vehicules.length === 0 && <p className="discret">Aucun véhicule ne vous est affecté.</p>}
      {donnees && donnees.vehicules.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Véhicule</th>
              <th>Depuis le</th>
              <th>Compteur</th>
              <th>Dernier relevé</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {donnees.vehicules.map((v) => (
              <tr key={v.id}>
                <td>{v.libelle}</td>
                <td>{dateFr(v.depuis)}</td>
                <td>{km(v.kilometrage)}</td>
                <td>{dateFr(v.dernierReleve)}</td>
                <td>
                  <button onClick={() => setReleve(v)}>Relever le compteur</button>{' '}
                  <button className="secondaire" onClick={() => setProbleme(v)}>
                    Signaler un problème
                  </button>{' '}
                  <button className="secondaire" onClick={() => setIncident(v)}>
                    Accident ou panne
                  </button>{' '}
                  <button className="secondaire" onClick={() => setReparation(v)}>
                    Demander une réparation
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {!!declares?.length && (
        <>
          <h2>Accidents et pannes que j'ai déclarés</h2>
          <TableauIncidents incidents={declares} gerer={false} onChange={rechargerDeclares} />
        </>
      )}
      {reparation && <DialogueDemandeReparation vehicules={[reparation]} onFermer={() => setReparation(null)} />}
      {incident && <DialogueIncident vehicules={[incident]} toutLeParc={declarer} onFermer={() => setIncident(null)} onFait={fait} />}
      {controle && (
        <DialogueControleDepart
          demandeId={controle.demande.id}
          vehicule={controle.demande.vehicule ?? ''}
          onFermer={() => setControle(null)}
          onFait={fait}
        />
      )}
      {retour && (
        <DialogueRetour
          demandeId={retour.demande.id}
          vehicule={retour.demande.vehicule ?? ''}
          kilometrage={retour.kilometrage}
          onFermer={() => setRetour(null)}
          onFait={fait}
        />
      )}
      {probleme && <DialogueSignalement vehicules={[probleme]} onFermer={() => setProbleme(null)} onFait={fait} />}
      {releve && (
        <DialogueReleve
          vehiculeId={releve.id}
          libelle={releve.libelle}
          kilometrage={releve.kilometrage}
          onFermer={() => setReleve(null)}
          onFait={fait}
        />
      )}
    </section>
  )
}
