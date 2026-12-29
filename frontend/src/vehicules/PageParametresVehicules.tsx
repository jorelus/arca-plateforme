import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { Section } from '../composants/Formulaire.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from '../rh/ChoixEntite.tsx'
import type { EntiteVue } from '../rh/types.ts'
import { useAccesVehicules } from './acces.ts'
import { Champ } from './Champs.tsx'
import ChampsFrequences from './ChampsFrequences.tsx'
import { htg, nombre } from './formats.ts'
import { enFrequences, enSaisieFrequences } from './frequences.ts'
import type { Intervalle, ParametresParc } from './types.ts'

/** Service qui gère le parc et délais de rappel (D-49). */
export default function PageParametresVehicules() {
  const { donnees, erreur, recharger } = useDonnees<ParametresParc>('/api/vehicules/parametres')
  const { donnees: intervalles } = useDonnees<Intervalle[]>('/api/vehicules/intervalles')
  return (
    <section>
      <h1>Paramètres des véhicules</h1>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && <Formulaire key={donnees.version} parametres={donnees} onEnregistre={recharger} />}
      {donnees?.limiteLogistique !== undefined && <Limites key={`limites-${donnees.version}`} parametres={donnees} onEnregistre={recharger} />}
      {donnees?.reservePourcent !== undefined && <EcartReserve key={`reserve-${donnees.version}`} parametres={donnees} onEnregistre={recharger} />}
      {intervalles && <Frequences intervalles={intervalles} />}
    </section>
  )
}

/** Formulaire des paramètres du parc. */
function Formulaire({ parametres: p, onEnregistre }: { parametres: ParametresParc; onEnregistre: () => void }) {
  const { gerer } = useAccesVehicules()
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/organigramme')
  const [service, setService] = useState(p.serviceGestionnaireId)
  const [rappelKm, setRappelKm] = useState(String(p.rappelKm))
  const [rappelJours, setRappelJours] = useState(String(p.rappelJours))
  const [echeanceJours, setEcheanceJours] = useState(String(p.echeanceJours))
  const [ecart, setEcart] = useState(String(p.ecartConsommation ?? 25))
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  // Enregistre les paramètres et affiche le résultat.
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setMessage(null)
    try {
      await api.put('/api/vehicules/parametres', {
        serviceGestionnaireId: service,
        rappelKm: nombre(rappelKm),
        rappelJours: nombre(rappelJours),
        echeanceJours: nombre(echeanceJours),
        ecartConsommation: nombre(ecart),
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
          <Champ libelle="Entretien et pièces : à moins de (km)" type="number" min={0} max={10000} required valeur={rappelKm} onChange={setRappelKm} />
          <Champ libelle="Entretien et pièces : à moins de (jours)" type="number" min={0} max={180} required valeur={rappelJours} onChange={setRappelJours} />
          <Champ libelle="Papiers et assurance : à moins de (jours)" type="number" min={0} max={180} required valeur={echeanceJours} onChange={setEcheanceJours} />
        </Section>
        <Section
          titre="Consommation"
          icone="carburant"
          teinte="violet"
          description="Les trois derniers pleins de chaque véhicule sont comparés à ses pleins précédents, sur un an."
        >
          <Champ libelle="Prévenir si la consommation dépasse l'habitude de (%)" type="number" min={5} max={90} required valeur={ecart} onChange={setEcart} />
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

/** Qui accorde une réparation, selon le devis ; seul le directeur dont relève la logistique règle ces montants. */
function Limites({ parametres: p, onEnregistre }: { parametres: ParametresParc; onEnregistre: () => void }) {
  const [logistique, setLogistique] = useState(p.limiteLogistique?.toString() ?? '')
  const [directeur, setDirecteur] = useState(p.limiteDab?.toString() ?? '')
  const [erreur, setErreur] = useState<string | null>(null)
  return (
    <form
      onSubmit={async (e) => {
        e.preventDefault()
        setErreur(null)
        try {
          await api.put('/api/vehicules/parametres/reparations', {
            limiteLogistique: nombre(logistique),
            limiteDab: nombre(directeur),
            version: p.version,
          })
          onEnregistre()
        } catch (ex) {
          setErreur(messageErreur(ex))
        }
      }}
    >
      <fieldset className="sans-cadre" disabled={!p.regleLimites}>
        <Section
          titre="Validation des réparations"
          icone="argent"
          teinte="brique"
          description="Seul le directeur administratif change ces montants. Les demandes déjà déposées gardent les anciens."
        >
          <Champ
            libelle="La logistique décide seule jusqu'à (HTG)"
            aide={p.limiteLogistique == null ? 'Vide : toute réparation passe par le directeur administratif.' : `Aujourd'hui : ${htg(p.limiteLogistique)}`}
            inputMode="decimal"
            valeur={logistique}
            onChange={setLogistique}
          />
          <Champ
            libelle="La Direction générale valide aussi au-delà de (HTG)"
            aide={p.limiteDab == null ? 'Vide : la Direction générale ne valide aucune réparation.' : `Aujourd'hui : ${htg(p.limiteDab)}`}
            inputMode="decimal"
            valeur={directeur}
            onChange={setDirecteur}
          />
        </Section>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        {p.regleLimites && (
          <div className="actions">
            <button type="submit">Enregistrer les montants</button>
          </div>
        )}
      </fieldset>
    </form>
  )
}

/** Écart accepté au contrôle de la réserve de carburant ; réglé par le directeur, puisque la logistique tient la réserve. */
function EcartReserve({ parametres: p, onEnregistre }: { parametres: ParametresParc; onEnregistre: () => void }) {
  const [pourcent, setPourcent] = useState(String(p.reservePourcent ?? ''))
  const [fixe, setFixe] = useState(String(p.reserveGallons ?? ''))
  const [erreur, setErreur] = useState<string | null>(null)
  return (
    <form
      onSubmit={async (e) => {
        e.preventDefault()
        setErreur(null)
        try {
          await api.put('/api/vehicules/parametres/reserve', { pourcent: nombre(pourcent), gallons: nombre(fixe), version: p.version })
          onEnregistre()
        } catch (ex) {
          setErreur(messageErreur(ex))
        }
      }}
    >
      <fieldset className="sans-cadre" disabled={!p.regleLimites}>
        <Section
          titre="Écart accepté dans la réserve de carburant"
          icone="carburant"
          teinte="ambre"
          description="Au-dessus de cet écart sur 30 jours, la logistique et le directeur administratif sont prévenus. Seul le directeur administratif le change."
        >
          <Champ
            libelle="Part des gallons sortis en 30 jours (%)"
            type="number"
            min={0}
            max={20}
            step="0.1"
            required
            valeur={pourcent}
            onChange={setPourcent}
          />
          <Champ
            libelle="Gallons ajoutés pour la précision de la mesure"
            aide="Exemple avec 1 % et 5 gallons : pour 500 gallons sortis, 10 gallons d'écart sont acceptés."
            type="number"
            min={0}
            max={1000}
            step="0.1"
            required
            valeur={fixe}
            onChange={setFixe}
          />
        </Section>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        {p.regleLimites && (
          <div className="actions">
            <button type="submit">Enregistrer l'écart accepté</button>
          </div>
        )}
      </fieldset>
    </form>
  )
}

/** Fréquence des entretiens de tout le parc ; un véhicule peut avoir la sienne, réglée sur sa fiche. */
function Frequences({ intervalles }: { intervalles: Intervalle[] }) {
  const { gerer } = useAccesVehicules()
  const [lignes, setLignes] = useState(() => enSaisieFrequences(intervalles))
  const [message, setMessage] = useState<{ texte: string; erreur: boolean } | null>(null)
  return (
    <form
      onSubmit={async (e) => {
        e.preventDefault()
        setMessage(null)
        try {
          await api.put('/api/vehicules/intervalles', enFrequences(lignes))
          setMessage({ texte: 'Fréquences enregistrées.', erreur: false })
        } catch (ex) {
          setMessage({ texte: messageErreur(ex), erreur: true })
        }
      }}
    >
      <fieldset className="sans-cadre" disabled={!gerer}>
        <Section
          titre="Fréquence des entretiens"
          icone="outil"
          teinte="vert"
          description="L'entretien est dû à la première échéance atteinte, en kilomètres ou en mois. Reprenez les chiffres du constructeur ou du garage. Une case vide ne compte pas."
        >
          <ChampsFrequences lignes={lignes} onChange={setLignes} />
        </Section>
        {message && (
          <p className={`alerte ${message.erreur ? 'alerte-erreur' : 'alerte-info'}`} role="status">
            {message.texte}
          </p>
        )}
        {gerer && (
          <div className="actions">
            <button type="submit">Enregistrer les fréquences</button>
          </div>
        )}
      </fieldset>
    </form>
  )
}
