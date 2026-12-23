import { useState } from 'react'
import { api } from '../api/client.ts'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import { dateHeure, pourChamp } from './formats.ts'
import type { FicheDemande, PermisDuParc, VehiculeChoix } from './types.ts'

/** Le gestionnaire du parc choisit un véhicule libre sur toute la période, et le chauffeur (RG-29). */
export default function DialogueAttribution({ demande: d, onFermer, onFait }: { demande: FicheDemande; onFermer: () => void; onFait: () => void }) {
  const { donnees: vehicules, erreur } = useDonnees<VehiculeChoix[]>(`/api/vehicules/demandes/${d.demande.id}/vehicules`)
  const [vehiculeId, setVehiculeId] = useState<number | null>(d.vehiculeId)
  const [conducteurId, setConducteurId] = useState<number | null>(null)
  const { donnees: parc } = useDonnees<PermisDuParc>('/api/vehicules/permis')
  const permis = parc?.permis.find((p) => p.agentId === conducteurId)
  const libres = vehicules?.filter((v) => !v.empechement) ?? []
  const occupes = vehicules?.filter((v) => v.empechement) ?? []
  return (
    <FormulaireDialogue
      titre={d.vehiculeId ? 'Changer de véhicule ou de chauffeur' : 'Attribuer un véhicule'}
      libelleEnvoi="Attribuer"
      icone="cle"
      teinte="vert"
      intro={`${d.demande.destination}, du ${dateHeure(d.demande.depart)} au ${dateHeure(d.demande.retour)}, ${d.demande.passagers} passager(s)${d.avecChauffeur ? ' et un chauffeur' : ''}.`}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/vehicules/demandes/${d.demande.id}/attribution`, { vehiculeId, conducteurId })
        onFait()
      }}
    >
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <fieldset className="liste-vehicules">
        <legend>Véhicules libres</legend>
        {vehicules && libres.length === 0 && <p className="discret">Aucun véhicule n'est libre à ces dates.</p>}
        {libres.map((v) => (
          <label key={v.id} className="case">
            <input type="radio" name="vehicule" required checked={vehiculeId === v.id} onChange={() => setVehiculeId(v.id)} />
            <span>
              {v.libelle}
              {v.places && <span className="discret"> – {v.places} places</span>}
              {v.avertissement && <span className="pastille pastille-ambre">{v.avertissement}</span>}
            </span>
          </label>
        ))}
        {occupes.length > 0 && (
          <details>
            <summary>{occupes.length} véhicule(s) non disponible(s)</summary>
            <ul className="tdb-liste">
              {occupes.map((v) => (
                <li key={v.id}>
                  {v.libelle} <span className="discret">– {v.empechement}</span>
                </li>
              ))}
            </ul>
          </details>
        )}
      </fieldset>
      <ChoixAgent
        libelle={d.avecChauffeur ? 'Chauffeur' : 'Conducteur (facultatif)'}
        valeur={conducteurId}
        onChange={setConducteurId}
        requis={d.avecChauffeur}
      />
      {parc && conducteurId != null && !permis && <p className="alerte alerte-info">Aucun permis de conduire n'est enregistré pour ce chauffeur.</p>}
      {permis && permis.dateExpiration < pourChamp(d.demande.retour).slice(0, 10) && (
        <p className="alerte alerte-erreur">Son permis de conduire expire le {dateFr(permis.dateExpiration)}, avant le retour de la mission.</p>
      )}
      {d.demande.conducteur && <p className="aide">Chauffeur actuel : {d.demande.conducteur}. Choisissez-le de nouveau pour le garder.</p>}
    </FormulaireDialogue>
  )
}
