import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { Section } from '../composants/Formulaire.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ } from './Champs.tsx'
import { nombre } from './formats.ts'
import type { ParametresParc } from './types.ts'

/** Service qui gère le parc et délais de rappel (D-49). */
export default function PageParametresVehicules() {
  const { donnees, erreur, recharger } = useDonnees<ParametresParc>('/api/vehicules/parametres')
  return (
    <section>
      <h1>Paramètres des véhicules</h1>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && <Formulaire key={donnees.version} parametres={donnees} onEnregistre={recharger} />}
    </section>
  )
}

function Formulaire({ parametres: p, onEnregistre }: { parametres: ParametresParc; onEnregistre: () => void }) {
  const { gerer } = useAccesVehicules()
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/organigramme')
  const [service, setService] = useState(p.serviceGestionnaireId)
  const [rappelKm, setRappelKm] = useState(String(p.rappelKm))
  const [rappelJours, setRappelJours] = useState(String(p.rappelJours))
  const [echeanceJours, setEcheanceJours] = useState(String(p.echeanceJours))
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setMessage(null)
    try {
      await api.put('/api/vehicules/parametres', {
        serviceGestionnaireId: service,
        rappelKm: nombre(rappelKm),
        rappelJours: nombre(rappelJours),
        echeanceJours: nombre(echeanceJours),
        version: p.version,
      })
      onEnregistre()
      setMessage({ texte: 'Paramètres enregistrés.', erreur: false })
    } catch (ex) {
      setMessage({ texte: messageErreur(ex), erreur: true })
    }
  }
  return (
    <form onSubmit={enregistrer}>
      <fieldset className="sans-cadre" disabled={!gerer}>
        <Section
          titre="Gestion du parc"
          icone="utilisateurs"
          teinte="bleu"
          description="Le directeur dont dépend ce service voit tout le parc et valide les demandes de véhicule en dernier."
        >
          <ChoixEntite libelle="Service qui gère le parc" entites={entites ?? []} valeur={service} onChange={setService} />
        </Section>
        <Section titre="Rappels" icone="horloge" teinte="ambre" description="Combien de temps avant l'échéance prévenir la logistique.">
          <Champ libelle="Entretien, batterie, pneus : à moins de (km)" type="number" min={0} max={10000} required valeur={rappelKm} onChange={setRappelKm} />
          <Champ libelle="Entretien, batterie, pneus : à moins de (jours)" type="number" min={0} max={180} required valeur={rappelJours} onChange={setRappelJours} />
          <Champ libelle="Assurance et documents : à moins de (jours)" type="number" min={0} max={180} required valeur={echeanceJours} onChange={setEcheanceJours} />
        </Section>
        {message && (
          <p className={`alerte ${message.erreur ? 'alerte-erreur' : 'alerte-info'}`} role="status">
            {message.texte}
          </p>
        )}
        {gerer && (
          <div className="actions">
            <button type="submit">Enregistrer</button>
          </div>
        )}
      </fieldset>
    </form>
  )
}
