import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import LieuNaissance, { type Naissance } from './LieuNaissance.tsx'
import {
  LIBELLES_ETAT_CIVIL,
  LIBELLES_NIVEAU_ETUDE,
  LIBELLES_STATUT_EMPLOI,
  type AgentDetail,
  type DossierVue,
  type EntiteVue,
  type EtatCivil,
  type NiveauEtude,
  type Referentiels,
  type StatutEmploi,
} from './types.ts'

type Saisie = Record<
  | 'matricule'
  | 'nom'
  | 'prenom'
  | 'sexe'
  | 'dateNaissance'
  | 'nif'
  | 'ninu'
  | 'telephone'
  | 'courriel'
  | 'adresse'
  | 'personneAPrevenir'
  | 'telephoneUrgence'
  | 'poste'
  | 'dateEntree'
  | 'diplome'
  | 'congeAnnuelContrat'
  | 'banqueCode'
  | 'numeroCompte',
  string
>

function initiale(a?: AgentDetail): Saisie {
  return {
    matricule: a?.matricule ?? '',
    nom: a?.nom ?? '',
    prenom: a?.prenom ?? '',
    sexe: a?.sexe ?? '',
    dateNaissance: a?.dateNaissance ?? '',
    nif: a?.nif ?? '',
    ninu: a?.ninu ?? '',
    telephone: a?.telephone ?? '',
    courriel: a?.courriel ?? '',
    adresse: a?.adresse ?? '',
    personneAPrevenir: a?.personneAPrevenir ?? '',
    telephoneUrgence: a?.telephoneUrgence ?? '',
    poste: a?.poste ?? '',
    dateEntree: a?.dateEntree ?? '',
    diplome: a?.diplome ?? '',
    congeAnnuelContrat: a?.congeAnnuelContrat == null ? '' : String(a.congeAnnuelContrat),
    banqueCode: a?.banqueCode ?? '',
    numeroCompte: a?.numeroCompte ?? '',
  }
}

/** Création ou modification d'un dossier du personnel (gestionnaire RH). */
export default function FormulaireAgent({
  agent,
  onFermer,
  onEnregistre,
  demande = false,
  onDemande,
}: {
  agent?: AgentDetail
  onFermer: () => void
  onEnregistre: (d: DossierVue) => void
  /** Gestionnaire RH : la modification devient une demande à faire accepter par le DRH ou un chef RH. */
  demande?: boolean
  onDemande?: () => void
}) {
  const [s, setS] = useState<Saisie>(initiale(agent))
  const [directionId, setDirectionId] = useState<number | null>(agent?.directionId ?? null)
  const [statutEmploi, setStatutEmploi] = useState<StatutEmploi>(agent?.statutEmploi ?? 'FONCTIONNAIRE')
  const [niveauEtude, setNiveauEtude] = useState<NiveauEtude | ''>(agent?.niveauEtude ?? '')
  const [etatCivil, setEtatCivil] = useState<EtatCivil | ''>(agent?.etatCivil ?? '')
  const [naissance, setNaissance] = useState<Naissance>({
    communeId: agent?.communeNaissance?.id ?? null,
    texte: agent?.lieuNaissance ?? '',
  })
  const [erreur, setErreur] = useState<string | null>(null)
  const [motif, setMotif] = useState('')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')
  const { donnees: referentiels } = useDonnees<Referentiels>('/api/rh/referentiels')

  const champ = (cle: keyof Saisie, libelle: string, type = 'text', requis = false, motif?: string, titre?: string) => (
    <label>
      {libelle}
      <input
        type={type}
        value={s[cle]}
        required={requis}
        pattern={motif}
        title={titre}
        onChange={(e) => setS({ ...s, [cle]: e.target.value })}
      />
    </label>
  )

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    const corps = Object.fromEntries(Object.entries(s).map(([k, v]) => [k, v.trim() === '' ? null : v.trim()]))
    const complet = {
      ...corps,
      niveauEtude: niveauEtude || null,
      etatCivil: etatCivil || null,
      numeroCompte: corps.banqueCode === null ? null : corps.numeroCompte,
      communeNaissanceId: naissance.communeId,
      lieuNaissance: naissance.communeId === null && naissance.texte.trim() !== '' ? naissance.texte.trim() : null,
      congeAnnuelContrat: corps.congeAnnuelContrat === null ? null : Number(corps.congeAnnuelContrat),
    }
    try {
      if (agent && demande) {
        await api.post(`/api/rh/agents/${agent.id}/demandes-modification`, {
          saisie: { ...complet, directionId, statutEmploi },
          motif: motif.trim() || null,
        })
        onDemande?.()
        return
      }
      const d = agent
        ? await api.put<DossierVue>(`/api/rh/agents/${agent.id}?version=${agent.version}`, { ...complet, directionId, statutEmploi })
        : await api.post<DossierVue>('/api/rh/agents', { ...complet, directionId, statutEmploi })
      onEnregistre(d)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  return (
    <Dialogue
      titre={agent ? (demande ? 'Demander une modification du dossier' : 'Modifier le dossier') : 'Nouveau dossier du personnel'}
      onFermer={onFermer}
    >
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
        <LieuNaissance communes={referentiels?.communes ?? []} valeur={naissance} onChange={setNaissance} />
        <label>
          État civil
          <select value={etatCivil} onChange={(e) => setEtatCivil(e.target.value as EtatCivil | '')}>
            <option value="">Non renseigné</option>
            {Object.entries(LIBELLES_ETAT_CIVIL).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        {champ('nif', 'NIF')}
        {champ('ninu', 'NINU (numéro d’identification nationale unique)')}
        {champ('telephone', 'Téléphone')}
        {champ('courriel', 'Courriel', 'email', false, '[^\\s@]+@[^\\s@]+\\.[^\\s@]+', 'Une adresse de la forme nom@domaine.ht')}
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
        {statutEmploi === 'CONSULTANT' && (
          <>
            {champ('congeAnnuelContrat', 'Congé annuel prévu au contrat (jours ouvrables par exercice)', 'number')}
            <p className="aide">Laissez vide si le contrat n'en prévoit pas : le consultant n'aura aucun jour.</p>
          </>
        )}
        {champ('dateEntree', "Date d'entrée à l'ARCA", 'date', true)}
        <label>
          Niveau d'étude
          <select value={niveauEtude} onChange={(e) => setNiveauEtude(e.target.value as NiveauEtude | '')}>
            <option value="">Non renseigné</option>
            {Object.entries(LIBELLES_NIVEAU_ETUDE).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        {champ('diplome', "Diplôme le plus élevé ou domaine d'études")}
        <label>
          Banque
          <select value={s.banqueCode} onChange={(e) => setS({ ...s, banqueCode: e.target.value })}>
            <option value="">Aucun compte renseigné</option>
            {referentiels?.banques.map((b) => (
              <option key={b.code} value={b.code}>
                {b.libelle}
              </option>
            ))}
          </select>
        </label>
        {s.banqueCode !== '' && champ('numeroCompte', 'Numéro de compte bancaire', 'text', true)}
        {demande && (
          <>
            <label>
              Motif de la demande
              <textarea value={motif} maxLength={500} onChange={(e) => setMotif(e.target.value)} />
            </label>
            <p className="aide">
              La modification sera appliquée quand le DRH ou un chef de service RH l'aura acceptée.
            </p>
          </>
        )}
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit">{demande ? 'Envoyer la demande' : 'Enregistrer'}</button>
        </div>
      </form>
    </Dialogue>
  )
}
