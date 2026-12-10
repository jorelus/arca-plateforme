import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import { LIBELLES_STATUT_EMPLOI, type AgentDetail, type DossierVue, type EntiteVue, type StatutEmploi } from './types.ts'

type Saisie = Record<
  | 'matricule'
  | 'nom'
  | 'prenom'
  | 'sexe'
  | 'dateNaissance'
  | 'lieuNaissance'
  | 'nif'
  | 'nin'
  | 'telephone'
  | 'courriel'
  | 'adresse'
  | 'personneAPrevenir'
  | 'telephoneUrgence'
  | 'poste'
  | 'dateEntree',
  string
>

function initiale(a?: AgentDetail): Saisie {
  return {
    matricule: a?.matricule ?? '',
    nom: a?.nom ?? '',
    prenom: a?.prenom ?? '',
    sexe: a?.sexe ?? '',
    dateNaissance: a?.dateNaissance ?? '',
    lieuNaissance: a?.lieuNaissance ?? '',
    nif: a?.nif ?? '',
    nin: a?.nin ?? '',
    telephone: a?.telephone ?? '',
    courriel: a?.courriel ?? '',
    adresse: a?.adresse ?? '',
    personneAPrevenir: a?.personneAPrevenir ?? '',
    telephoneUrgence: a?.telephoneUrgence ?? '',
    poste: a?.poste ?? '',
    dateEntree: a?.dateEntree ?? '',
  }
}

/** Création ou modification d'un dossier du personnel (gestionnaire RH). */
export default function FormulaireAgent({
  agent,
  onFermer,
  onEnregistre,
}: {
  agent?: AgentDetail
  onFermer: () => void
  onEnregistre: (d: DossierVue) => void
}) {
  const [s, setS] = useState<Saisie>(initiale(agent))
  const [directionId, setDirectionId] = useState<number | null>(agent?.directionId ?? null)
  const [statutEmploi, setStatutEmploi] = useState<StatutEmploi>(agent?.statutEmploi ?? 'FONCTIONNAIRE')
  const [erreur, setErreur] = useState<string | null>(null)
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')

  const champ = (cle: keyof Saisie, libelle: string, type = 'text', requis = false) => (
    <label>
      {libelle}
      <input type={type} value={s[cle]} required={requis} onChange={(e) => setS({ ...s, [cle]: e.target.value })} />
    </label>
  )

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    const corps = Object.fromEntries(Object.entries(s).map(([k, v]) => [k, v.trim() === '' ? null : v.trim()]))
    try {
      const d = agent
        ? await api.put<DossierVue>(`/api/rh/agents/${agent.id}?version=${agent.version}`, { ...corps, directionId, statutEmploi })
        : await api.post<DossierVue>('/api/rh/agents', { ...corps, directionId, statutEmploi })
      onEnregistre(d)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue titre={agent ? 'Modifier le dossier' : 'Nouveau dossier du personnel'} onFermer={onFermer}>
      <form onSubmit={enregistrer}>
        {champ('matricule', 'Matricule', 'text', true)}
        {champ('nom', 'Nom', 'text', true)}
        {champ('prenom', 'Prénom', 'text', true)}
        <label>
          Sexe
          <select value={s.sexe} onChange={(e) => setS({ ...s, sexe: e.target.value })}>
            <option value="">—</option>
            <option value="F">Féminin</option>
            <option value="M">Masculin</option>
          </select>
        </label>
        {champ('dateNaissance', 'Date de naissance', 'date')}
        {champ('lieuNaissance', 'Lieu de naissance')}
        {champ('nif', 'NIF')}
        {champ('nin', 'NIN')}
        {champ('telephone', 'Téléphone')}
        {champ('courriel', 'Courriel', 'email')}
        {champ('adresse', 'Adresse')}
        {champ('personneAPrevenir', 'Personne à prévenir')}
        {champ('telephoneUrgence', "Téléphone en cas d'urgence")}
        {champ('poste', 'Poste')}
        {entites && <ChoixEntite libelle="Affectation" entites={entites} valeur={directionId} onChange={setDirectionId} />}
        <label>
          Statut d'emploi
          <select value={statutEmploi} onChange={(e) => setStatutEmploi(e.target.value as StatutEmploi)}>
            {Object.entries(LIBELLES_STATUT_EMPLOI).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        {champ('dateEntree', "Date d'entrée à l'ARCA", 'date', true)}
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
