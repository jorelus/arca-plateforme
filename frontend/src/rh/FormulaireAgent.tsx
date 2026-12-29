import { useState, type FormEvent } from 'react'
import { api, requete } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Section } from '../composants/Formulaire.tsx'
import Icone from '../composants/Icone.tsx'
import { messageErreur, useDonnees } from '../composants/outils.ts'
import ChampTelephone from './ChampTelephone.tsx'
import ChoixEntite from './ChoixEntite.tsx'
import { formaterCarte, formaterNif } from './formats.ts'
import LieuNaissance, { type Naissance } from './LieuNaissance.tsx'
import { ChampPrimes, type PrimeSaisie } from './Remuneration.tsx'
import {
  LIBELLES_CATEGORIE_PIECE,
  LIBELLES_ETAT_CIVIL,
  LIBELLES_MODE_PAIEMENT,
  LIBELLES_NIVEAU_ETUDE,
  LIBELLES_STATUT_EMPLOI,
  type AgentDetail,
  type CategoriePiece,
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
  | 'dateContrat'
  | 'dateFinContrat'
  | 'banqueCode'
  | 'numeroCompte'
  | 'modePaiement'
  | 'salaireMensuel'
  | 'carteNumero'
  | 'carteBanqueCode'
  | 'carteMontant',
  string
>

/** Valeurs de départ du formulaire : le dossier existant, ou des champs vides. */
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
    dateContrat: a?.dateContrat ?? '',
    dateFinContrat: a?.dateFinContrat ?? '',
    banqueCode: a?.banqueCode ?? '',
    numeroCompte: a?.numeroCompte ?? '',
    modePaiement: a?.modePaiement ?? '',
    salaireMensuel: a?.salaireMensuel == null ? '' : String(a.salaireMensuel),
    carteNumero: formaterCarte(a?.carteNumero ?? ''),
    carteBanqueCode: a?.carteBanqueCode ?? '',
    carteMontant: a?.carteMontant == null ? '' : String(a.carteMontant),
  }
}

interface PieceACreer {
  cle: number
  categorie: CategoriePiece
  libelle: string
  fichier: File | null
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
  const [primes, setPrimes] = useState<PrimeSaisie[]>(
    (agent?.primes ?? []).map((p, i) => ({ cle: i, libelle: p.libelle, montant: String(p.montant), periodicite: p.periodicite })),
  )
  const [erreur, setErreur] = useState<string | null>(null)
  const [motif, setMotif] = useState('')
  const [pieces, setPieces] = useState<PieceACreer[]>([])
  const [cree, setCree] = useState<DossierVue | null>(null)
  const [reprise, setReprise] = useState(false)
  const [enCours, setEnCours] = useState(false)
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')
  const { donnees: referentiels } = useDonnees<Referentiels>('/api/rh/referentiels')

  const depart = initiale(agent)
  const virement = s.modePaiement === 'VIREMENT'
  // Demande de modification : les champs changés sont signalés, pour relire avant d'envoyer.
  const modifie = (cle: keyof Saisie) => demande && s[cle].trim() !== depart[cle].trim()
  const etiquette = (libelle: string, requis: boolean, change: boolean) => (
    <span>
      {libelle}
      {requis && <Requis />}
      {change && <span className="libelle-modifie" aria-hidden="true" />}
    </span>
  )
  const champ = (
    cle: keyof Saisie,
    libelle: string,
    type = 'text',
    requis = false,
    motif?: string,
    titre?: string,
    indication?: string,
  ) => (
    <label className={modifie(cle) ? 'champ-modifie' : undefined}>
      {etiquette(libelle, requis, modifie(cle))}
      <input
        type={type}
        value={s[cle]}
        required={requis}
        pattern={motif}
        title={titre}
        placeholder={indication}
        onChange={(e) => setS({ ...s, [cle]: e.target.value })}
      />
    </label>
  )

  const champMontant = (cle: 'salaireMensuel' | 'carteMontant', libelle: string) => (
    <label className={modifie(cle) ? 'champ-modifie' : undefined}>
      {etiquette(libelle, false, modifie(cle))}
      <input type="number" min="0" step="0.01" value={s[cle]} onChange={(e) => setS({ ...s, [cle]: e.target.value })} />
    </label>
  )

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    const corps = Object.fromEntries(Object.entries(s).map(([k, v]) => [k, v.trim() === '' ? null : v.trim()]))
    const complet = {
      ...corps,
      // Le matricule est attribué par la plateforme, sauf reprise ; il ne change plus ensuite.
      matricule: agent ? agent.matricule : reprise ? corps.matricule : null,
      niveauEtude: niveauEtude || null,
      etatCivil: etatCivil || null,
      numeroCompte: corps.banqueCode === null ? null : corps.numeroCompte,
      communeNaissanceId: naissance.communeId,
      lieuNaissance: naissance.communeId === null && naissance.texte.trim() !== '' ? naissance.texte.trim() : null,
      congeAnnuelContrat: corps.congeAnnuelContrat === null ? null : Number(corps.congeAnnuelContrat),
      salaireMensuel: corps.salaireMensuel === null ? null : Number(corps.salaireMensuel),
      carteNumero: corps.carteNumero?.replace(/\s/g, '') ?? null,
      carteMontant: corps.carteMontant === null ? null : Number(corps.carteMontant),
      primes: primes.map((p) => ({ libelle: p.libelle.trim(), montant: Number(p.montant), periodicite: p.periodicite })),
    }
    if (pieces.some((p) => !p.fichier)) {
      setErreur('Choisissez un fichier pour chaque pièce, ou retirez la ligne.')
      return
    }
    setEnCours(true)
    try {
      if (agent && demande) {
        await api.post(`/api/rh/agents/${agent.id}/demandes-modification`, {
          saisie: { ...complet, directionId, statutEmploi },
          motif: motif.trim() || null,
        })
        onDemande?.()
        return
      }
      const d =
        cree ??
        (agent
          ? await api.put<DossierVue>(`/api/rh/agents/${agent.id}?version=${agent.version}`, { ...complet, directionId, statutEmploi })
          : await api.post<DossierVue>('/api/rh/agents', { ...complet, directionId, statutEmploi }))
      setCree(d)
      // Les pièces choisies à la création suivent le dossier ; une pièce refusée reste à corriger ici.
      const restantes: PieceACreer[] = []
      const echecs: string[] = []
      for (const p of pieces) {
        const donnees = new FormData()
        donnees.append('fichier', p.fichier as File)
        const params = new URLSearchParams({ categorie: p.categorie, libelle: p.libelle.trim() || LIBELLES_CATEGORIE_PIECE[p.categorie] })
        try {
          await requete('POST', `/api/rh/agents/${d.agent.id}/pieces?${params}`, donnees)
        } catch (ex) {
          restantes.push(p)
          echecs.push(`${(p.fichier as File).name} : ${messageErreur(ex)}`)
        }
      }
      if (echecs.length > 0) {
        setPieces(restantes)
        setErreur(`Dossier enregistré, mais ces pièces n'ont pas été ajoutées : ${echecs.join(' ; ')}`)
        return
      }
      onEnregistre(d)
    } catch (ex) {
      setErreur(messageErreur(ex))
    } finally {
      setEnCours(false)
    }
  }

  return (
    <Dialogue
      titre={agent ? (demande ? 'Demander une modification du dossier' : 'Modifier le dossier') : 'Nouveau dossier du personnel'}
      onFermer={onFermer}
      grande
    >
      <form onSubmit={enregistrer}>
        <NoteRequis />
        {demande && (
          <p className="alerte alerte-info pleine-largeur">
            Modifiez les champs voulus : ils sont signalés « modifié ». Le DRH ou un chef de service RH acceptera
            tout ou partie des changements, sans rien ressaisir.
          </p>
        )}
        <Section titre="Identité" icone="personne" teinte="bleu">
          {agent ? (
            <label>
              Matricule
              <input value={agent.matricule} disabled title="Le matricule ne change pas : c'est le même sur le badge et dans tous les dossiers." />
            </label>
          ) : (
            <div className="pleine-largeur">
              <label>
                Matricule
                <input
                  value={reprise ? s.matricule : ''}
                  disabled={!reprise}
                  required={reprise}
                  placeholder={reprise ? 'Matricule actuel de l’agent' : 'Attribué à l’enregistrement (ex. PIEM-00012)'}
                  onChange={(e) => setS({ ...s, matricule: e.target.value })}
                />
              </label>
              <label className="case">
                <input type="checkbox" checked={reprise} onChange={(e) => setReprise(e.target.checked)} />
                Agent déjà en poste : garder son matricule actuel
              </label>
            </div>
          )}
          {champ('nom', 'Nom', 'text', true)}
          {champ('prenom', 'Prénom', 'text', true)}
          <label className={modifie('sexe') ? 'champ-modifie' : undefined}>
            {etiquette('Sexe', false, modifie('sexe'))}
            <select value={s.sexe} onChange={(e) => setS({ ...s, sexe: e.target.value })}>
              <option value="">Non renseigné</option>
              <option value="F">Féminin</option>
              <option value="M">Masculin</option>
            </select>
          </label>
          {champ('dateNaissance', 'Date de naissance', 'date')}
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
          <div className="pleine-largeur">
            <LieuNaissance communes={referentiels?.communes ?? []} valeur={naissance} onChange={setNaissance} />
          </div>
          <label className={modifie('nif') ? 'champ-modifie' : undefined}>
            {etiquette('NIF', false, modifie('nif'))}
            <input
              value={s.nif}
              inputMode="numeric"
              placeholder="000-000-000-0"
              pattern="\d{3}-\d{3}-\d{3}-\d"
              title="Dix chiffres : 000-000-000-0"
              onChange={(e) => setS({ ...s, nif: formaterNif(e.target.value) })}
            />
          </label>
          {champ('ninu', 'NINU (numéro d’identification nationale unique)')}
        </Section>

        <Section titre="Coordonnées" icone="telephone" teinte="vert">
          <ChampTelephone libelle="Téléphone" valeur={s.telephone} onChange={(v) => setS({ ...s, telephone: v })} />
          {champ('courriel', 'Courriel', 'email', false, '[^\\s@]+@[^\\s@]+\\.[^\\s@]+', 'Une adresse de la forme nom@domaine.ht', 'nom@domaine.ht')}
          <div className="pleine-largeur">{champ('adresse', 'Adresse', 'text', false, undefined, undefined, 'Rue, quartier, commune')}</div>
          {champ('personneAPrevenir', 'Personne à prévenir', 'text', false, undefined, undefined, 'Nom et lien (ex. épouse)')}
          <ChampTelephone
            libelle="Téléphone en cas d'urgence"
            valeur={s.telephoneUrgence}
            onChange={(v) => setS({ ...s, telephoneUrgence: v })}
          />
        </Section>

        <Section titre="Emploi" icone="mallette" teinte="violet">
          {champ('poste', 'Poste', 'text', false, undefined, undefined, 'Ex. : Comptable')}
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
          {statutEmploi === 'CONTRACTUEL' && (
            <div className="pleine-largeur">
              {champ('dateContrat', 'Date de signature du contrat', 'date')}
              <p className="aide">
                Le contractuel a droit au congé annuel dès le troisième mois après cette date. Vide : la date d'entrée
                sert de point de départ. À mettre à jour à chaque renouvellement du contrat.
              </p>
            </div>
          )}
          {(statutEmploi === 'CONTRACTUEL' || statutEmploi === 'CONSULTANT') && (
            <div className="pleine-largeur">
              {champ('dateFinContrat', 'Fin du contrat en cours', 'date')}
              <p className="aide">SIGA prévient la RH avant cette date. À mettre à jour à chaque renouvellement.</p>
            </div>
          )}
          {statutEmploi === 'CONSULTANT' && (
            <div className="pleine-largeur">
              {champ('congeAnnuelContrat', 'Congé annuel prévu au contrat (jours ouvrables par exercice)', 'number')}
              <p className="aide">Laissez vide si le contrat n'en prévoit pas : le consultant n'aura aucun jour.</p>
            </div>
          )}
        </Section>

        <Section titre="Formation" icone="diplome" teinte="ambre">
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
        </Section>

        <Section
          titre="Rémunération"
          icone="argent"
          teinte="vert"
          description="Montants en gourdes. Visible seulement par l'agent et la direction des ressources humaines."
        >
          {champMontant('salaireMensuel', 'Salaire mensuel brut (HTG)')}
          <ChampPrimes primes={primes} onChange={setPrimes} />
        </Section>

        <Section
          titre="Carte de débit"
          icone="badge"
          teinte="sarcelle"
          description="La somme versée sur la carte s'ajoute au salaire. Ne notez jamais le code secret de la carte."
        >
          <label className={modifie('carteBanqueCode') ? 'champ-modifie' : undefined}>
            {etiquette('Banque de la carte', false, modifie('carteBanqueCode'))}
            <select value={s.carteBanqueCode} onChange={(e) => setS({ ...s, carteBanqueCode: e.target.value })}>
              <option value="">Non renseignée</option>
              {referentiels?.banques.map((b) => (
                <option key={b.code} value={b.code}>
                  {b.libelle}
                </option>
              ))}
            </select>
          </label>
          <label className={modifie('carteNumero') ? 'champ-modifie' : undefined}>
            {etiquette('Numéro de la carte', false, modifie('carteNumero'))}
            <input
              value={s.carteNumero}
              inputMode="numeric"
              autoComplete="off"
              placeholder="0000 0000 0000 0000"
              pattern="[0-9 ]{14,23}"
              title="De 12 à 19 chiffres"
              onChange={(e) => setS({ ...s, carteNumero: formaterCarte(e.target.value) })}
            />
          </label>
          {champMontant('carteMontant', 'Versement mensuel (HTG)')}
        </Section>

        <Section
          titre="Paiement du salaire"
          icone="banque"
          teinte="ambre"
          description="Par chèque, ou par virement sur le compte bancaire de l'agent."
        >
          <label className={modifie('modePaiement') ? 'champ-modifie' : undefined}>
            {etiquette('Mode de paiement', false, modifie('modePaiement'))}
            <select value={s.modePaiement} onChange={(e) => setS({ ...s, modePaiement: e.target.value })}>
              <option value="">Non précisé</option>
              {Object.entries(LIBELLES_MODE_PAIEMENT).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </label>
          <label className={modifie('banqueCode') ? 'champ-modifie' : undefined}>
            {etiquette('Banque', virement, modifie('banqueCode'))}
            <select value={s.banqueCode} required={virement} onChange={(e) => setS({ ...s, banqueCode: e.target.value })}>
              <option value="">Aucun compte renseigné</option>
              {referentiels?.banques.map((b) => (
                <option key={b.code} value={b.code}>
                  {b.libelle}
                </option>
              ))}
            </select>
          </label>
          {s.banqueCode !== '' && champ('numeroCompte', 'Numéro de compte bancaire', 'text', true)}
        </Section>

        {!agent && (
          <fieldset className="section-formulaire teinte-brique">
            <legend>
              <span className="vignette vignette-petite" aria-hidden="true">
                <Icone nom="dossier" taille={16} />
              </span>
              Pièces du dossier (facultatif)
            </legend>
            <p className="aide section-description">
              Carte d'identité, acte de naissance, diplômes… Vous pourrez en ajouter d'autres depuis la fiche.
            </p>
            {pieces.map((p, i) => (
              <div key={p.cle} className="grille-2">
                <label>
                  Nature
                  <select
                    value={p.categorie}
                    onChange={(e) => setPieces(pieces.map((x, j) => (j === i ? { ...x, categorie: e.target.value as CategoriePiece } : x)))}
                  >
                    {Object.entries(LIBELLES_CATEGORIE_PIECE).map(([v, l]) => (
                      <option key={v} value={v}>
                        {l}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Intitulé (facultatif)
                  <input
                    value={p.libelle}
                    maxLength={200}
                    onChange={(e) => setPieces(pieces.map((x, j) => (j === i ? { ...x, libelle: e.target.value } : x)))}
                  />
                </label>
                <label>
                  Fichier (PDF, ou photo JPEG ou PNG)
                  <input
                    type="file"
                    accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                    onChange={(e) => setPieces(pieces.map((x, j) => (j === i ? { ...x, fichier: e.target.files?.[0] ?? null } : x)))}
                  />
                </label>
                <button type="button" className="lien" onClick={() => setPieces(pieces.filter((_, j) => j !== i))}>
                  Retirer cette pièce
                </button>
              </div>
            ))}
            <button
              type="button"
              className="secondaire"
              onClick={() =>
                setPieces([...pieces, { cle: Date.now(), categorie: pieces.length === 0 ? 'IDENTITE' : 'AUTRE', libelle: '', fichier: null }])
              }
            >
              Ajouter une pièce
            </button>
          </fieldset>
        )}
        {demande && (
          <Section titre="Motif de la demande" icone="commentaire" teinte="sarcelle" colonnes={false}>
            <label>
              Motif (facultatif)
              <textarea
                value={motif}
                maxLength={500}
                rows={3}
                placeholder="Ex. : nouveau numéro communiqué par l'agent, pièce jointe au dossier"
                onChange={(e) => setMotif(e.target.value)}
              />
              <span className="aide">Aide le validateur à décider. {500 - motif.length} caractères restants.</span>
            </label>
          </Section>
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
          <button type="submit" disabled={enCours}>
            {enCours ? 'Envoi…' : demande ? 'Envoyer la demande' : cree ? 'Ajouter les pièces restantes' : 'Enregistrer'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
