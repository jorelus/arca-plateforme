import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import { LIBELLES_ETAT_INTERIM, type CandidatInterim, type InterimVue } from './interims.ts'

type Fenetre = { action: 'designer' | 'sans' | 'activer' | 'terminer'; interim: InterimVue }

/**
 * Responsables en congé ou bientôt : le responsable propose son remplaçant, l'accord du DG sur le congé le
 * désigne, l'administrateur ouvre ses accès pour la période.
 */
export default function PageInterims() {
  const { donnees, erreur, recharger } = useDonnees<InterimVue[]>('/api/rh/interims')
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const fait = (texte: string) => {
    setMessage(texte)
    setFenetre(null)
    recharger()
  }
  const fermer = () => setFenetre(null)
  const enAttente = donnees?.filter((i) => i.etat === null || i.etat === 'DESIGNE').length ?? 0
  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Intérims</h1>
          <p className="discret sous-titre">
            Responsables en congé ou bientôt. Le DG désigne le remplaçant en accordant le congé, puis l'administrateur ouvre
            ses accès jusqu'à la veille du retour. Pour son propre congé, le DG choisit lui-même.
          </p>
        </div>
        {enAttente > 0 && <span className="pastille pastille-attente">{enAttente} à régler</span>}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
      {donnees?.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun responsable en congé.</strong>
          <span className="discret">Dès qu'un congé est accordé à un responsable, il apparaît ici.</span>
        </div>
      )}
      {donnees?.map((i) => (
        <CarteInterim key={i.demandeId} interim={i} ouvrir={(action) => setFenetre({ action, interim: i })} />
      ))}
      {fenetre?.action === 'designer' && <Designation interim={fenetre.interim} onFermer={fermer} onFait={fait} />}
      {fenetre?.action === 'sans' && <SansInterim interim={fenetre.interim} onFermer={fermer} onFait={fait} />}
      {fenetre?.action === 'activer' && <Activation interim={fenetre.interim} onFermer={fermer} onFait={fait} />}
      {fenetre?.action === 'terminer' && <Arret interim={fenetre.interim} onFermer={fermer} onFait={fait} />}
    </section>
  )
}

/** Le DG a choisi quelqu'un hors de l'ARCA : l'intérim est réglé sans rôle à ouvrir. */
const exterieur = (i: InterimVue) => i.congeDuDg && i.etat === 'ACTIF' && i.roles.length === 0

/** Une absence de responsable : où en est l'intérim et ce que la personne connectée peut y faire. */
function CarteInterim({ interim: i, ouvrir }: { interim: InterimVue; ouvrir: (action: Fenetre['action']) => void }) {
  const aRegler = i.etat === null || i.etat === 'DESIGNE'
  return (
    <article className="carte-demande" aria-label={`Intérim de ${i.absent}`}>
      <header className="carte-demande-entete">
        <div>
          <h2>{i.absent}</h2>
          <span className="discret">{[i.fonction, ...i.entites].filter(Boolean).join(' · ')}</span>
        </div>
        <span className={`pastille ${aRegler ? 'pastille-attente' : ''}`}>{LIBELLES_ETAT_INTERIM[i.etat ?? 'A_DESIGNER']}</span>
      </header>
      <p>
        {i.du <= aujourdhuiIso() ? 'En congé depuis le' : 'En congé à partir du'} <strong>{dateFr(i.du)}</strong>, retour le{' '}
        <strong>{dateFr(i.reprise)}</strong>.
      </p>
      {i.etat === null && (
        <p>
          {i.propose ? (
            <>
              Remplaçant proposé : <strong>{i.propose}</strong>, à confirmer par le DG.
            </>
          ) : (
            "Le responsable n'a proposé personne."
          )}
        </p>
      )}
      {(i.etat === 'DESIGNE' || i.etat === 'ACTIF') && (
        <p>
          Intérim assuré par <strong>{i.remplacant}</strong>, du {dateFr(i.du)} au {dateFr(i.au)}
          {i.etat === 'DESIGNE' && ". Ses accès ne sont pas encore ouverts par l'administrateur"}.
          {exterieur(i) && " Personne extérieure à l'ARCA, sans accès à SIGA."}
          {i.acte && ` Acte : ${i.acte}.`}
        </p>
      )}
      {i.etat === 'ACTIF' && i.roles.length > 0 && (
        <p className="discret">
          Accès ouverts : {i.roles.map((r) => `${r.libelle} (${r.portee})`).join(', ')}. Ils s'arrêtent seuls le {dateFr(i.au)} au
          soir.
        </p>
      )}
      {i.etat && (
        <p className="discret">
          Décidé par {i.decidePar} le {dateHeureFr(i.decideLe)}
          {i.motif && `. Motif : ${i.motif}`}
        </p>
      )}
      <div className="actions">
        {i.peutTerminer && (
          <button className="secondaire bouton-danger" onClick={() => ouvrir('terminer')}>
            Arrêter l'intérim
          </button>
        )}
        {i.peutDesigner && i.etat !== 'SANS_INTERIM' && (
          <button className="secondaire" onClick={() => ouvrir('sans')}>
            Pas d'intérim
          </button>
        )}
        {i.peutDesigner && (
          <button className={i.remplacant ? 'secondaire' : undefined} onClick={() => ouvrir('designer')}>
            {i.remplacant ? 'Changer de remplaçant' : i.propose ? 'Confirmer le remplaçant' : 'Désigner le remplaçant'}
          </button>
        )}
        {i.peutActiver && <button onClick={() => ouvrir('activer')}>Ouvrir les accès</button>}
      </div>
    </article>
  )
}

interface PropsFenetre {
  interim: InterimVue
  onFermer: () => void
  onFait: (message: string) => void
}

/** Choix du remplaçant ; la personne proposée par le responsable est déjà choisie. */
function Designation(props: PropsFenetre) {
  const { interim: i, onFermer } = props
  const { donnees, erreur } = useDonnees<CandidatInterim[]>(`/api/rh/interims/${i.demandeId}/candidats`)
  // Le formulaire attend la liste : sa première proposition remplit le champ.
  if (donnees) {
    const Choix = i.congeDuDg ? InterimaireDuDg : ChoixDuRemplacant
    return <Choix {...props} candidats={donnees} />
  }
  return (
    <FormulaireRubrique
      titre={`Intérim de ${i.absent}`}
      libelle="Désigner"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => undefined}
    >
      <p className={erreur ? 'alerte alerte-erreur' : 'discret'}>{erreur ?? 'Chargement…'}</p>
    </FormulaireRubrique>
  )
}

type PropsChoix = PropsFenetre & { candidats: CandidatInterim[] }

/** Le DG choisit son intérimaire : d'habitude un homologue du MEF, sinon quelqu'un de l'ARCA. */
function InterimaireDuDg({ interim: i, onFermer, onFait, candidats }: PropsChoix) {
  const [dehors, setDehors] = useState(true)
  const [nom, setNom] = useState('')
  const [fonction, setFonction] = useState('')
  const [acte, setActe] = useState('')
  if (!dehors) return <ChoixDuRemplacant interim={i} onFermer={onFermer} onFait={onFait} candidats={candidats} retour={() => setDehors(true)} />
  return (
    <FormulaireRubrique
      titre="Votre intérimaire"
      libelle="Enregistrer"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/interims/${i.demandeId}/exterieur`, {
          nom: nom.trim(),
          fonction: fonction.trim(),
          acte: acte.trim() || null,
        })
        onFait(`${nom.trim()} assure votre intérim.`)
      }}
    >
      <Intro icone="utilisateurs" teinte="bleu" titre={`Du ${dateFr(i.du)} au ${dateFr(i.au)}`}>
        Personne extérieure à l'ARCA, par exemple un homologue du MEF. Elle n'aura pas d'accès à SIGA.
      </Intro>
      <label>
        <span>
          Nom et prénom <Requis />
        </span>
        <input required maxLength={150} value={nom} onChange={(e) => setNom(e.target.value)} />
      </label>
      <label>
        <span>
          Fonction et institution <Requis />
        </span>
        <input required maxLength={200} value={fonction} onChange={(e) => setFonction(e.target.value)} />
      </label>
      <label>
        Référence de la lettre (facultatif)
        <input maxLength={200} value={acte} onChange={(e) => setActe(e.target.value)} />
      </label>
      <p>
        <button type="button" className="secondaire" onClick={() => setDehors(false)}>
          Choisir plutôt quelqu'un de l'ARCA
        </button>
      </p>
    </FormulaireRubrique>
  )
}

function ChoixDuRemplacant({ interim: i, onFermer, onFait, candidats, retour }: PropsChoix & { retour?: () => void }) {
  const proposition = candidats.find((c) => c.propose && !c.empechement) ?? null
  const [choisi, setChoisi] = useState<number | null>(proposition?.utilisateurId ?? null)
  const [motif, setMotif] = useState('')
  const candidat = candidats.find((c) => c.utilisateurId === choisi)
  const motifRequis = candidat !== undefined && !candidat.memeRang
  return (
    <FormulaireRubrique
      titre={`Intérim de ${i.absent}`}
      libelle="Désigner"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/interims/${i.demandeId}/designation`, { remplacantId: choisi, motif: motif.trim() || null })
        onFait(`${candidat?.nom} assure l'intérim de ${i.absent}. L'administrateur est prévenu s'il a des accès à ouvrir.`)
      }}
    >
      <Intro icone="utilisateurs" teinte="bleu" titre={`Du ${dateFr(i.du)} au ${dateFr(i.au)}`}>
        {proposition
          ? `${i.absent} propose ${proposition.nom}. Vous pouvez choisir une autre personne.`
          : i.propose
            ? `${i.absent} propose ${i.propose}, qui ne peut pas être choisi à ces dates. Choisissez une autre personne.`
            : `${i.absent} n'a proposé personne. Les responsables de même rang sont en tête de liste.`}
      </Intro>
      <ChoixListe
        libelle="Remplaçant"
        requis
        valeur={choisi}
        onChange={setChoisi}
        saisieInitiale={proposition?.nom ?? ''}
        options={candidats.map((c) => ({
          id: c.utilisateurId,
          libelle: c.nom,
          detail: c.memeRang ? `${c.detail} · même rang` : c.detail,
          empechement: c.empechement ?? undefined,
        }))}
      />
      <label>
        <span>
          Motif{motifRequis ? <Requis /> : ' (facultatif)'}
        </span>
        <textarea required={motifRequis} maxLength={500} rows={2} value={motif} onChange={(e) => setMotif(e.target.value)} />
      </label>
      <p className="aide">
        Le remplaçant est de même rang que le responsable et a les mêmes pouvoirs jusqu'à son retour (décret du 17 mai 2005
        sur l'organisation de l'administration centrale, art. 172). Pour une personne d'un autre rang, indiquez pourquoi.
      </p>
      {retour && (
        <p>
          <button type="button" className="secondaire" onClick={retour}>
            Choisir plutôt une personne extérieure
          </button>
        </p>
      )}
    </FormulaireRubrique>
  )
}

/** Le DG juge qu'aucun remplaçant n'est nécessaire. */
function SansInterim({ interim: i, onFermer, onFait }: PropsFenetre) {
  const [motif, setMotif] = useState('')
  return (
    <FormulaireRubrique
      titre={`Pas d'intérim pour ${i.absent} ?`}
      libelle="Confirmer"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/interims/${i.demandeId}/sans-interim`, { motif: motif.trim() || null })
        onFait(`Pas d'intérim pour ${i.absent}.`)
      }}
    >
      <Intro icone="alerte" teinte="ambre" titre={`Du ${dateFr(i.du)} au ${dateFr(i.au)}`}>
        Les demandes qui attendent {i.absent} attendront son retour. Vous pourrez encore désigner quelqu'un.
      </Intro>
      <label>
        Motif (facultatif)
        <textarea maxLength={500} rows={2} value={motif} onChange={(e) => setMotif(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}

/** L'administrateur ouvre au remplaçant les rôles du responsable, tous cochés au départ. */
function Activation({ interim: i, onFermer, onFait }: PropsFenetre) {
  const [choix, setChoix] = useState(() => i.roles.filter((r) => !r.dejaDetenu).map((r) => r.attributionId))
  const basculer = (id: number) => setChoix((c) => (c.includes(id) ? c.filter((x) => x !== id) : [...c, id]))
  return (
    <FormulaireRubrique
      titre={`Ouvrir les accès de ${i.remplacant}`}
      libelle="Ouvrir les accès"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/interims/${i.demandeId}/activation`, { attributionIds: choix })
        onFait(`Accès de ${i.remplacant} ouverts du ${dateFr(i.du)} au ${dateFr(i.au)}.`)
      }}
    >
      <Intro icone="cle" teinte="sarcelle" titre={`Intérim de ${i.absent}, du ${dateFr(i.du)} au ${dateFr(i.au)}`}>
        Désigné par {i.decidePar}. Les accès s'arrêtent seuls la veille du retour.
      </Intro>
      <fieldset className="section-formulaire">
        <legend>Rôles à ouvrir</legend>
        {i.roles.map((r) => (
          <label key={r.attributionId} className="case">
            <input
              type="checkbox"
              checked={r.dejaDetenu || choix.includes(r.attributionId)}
              disabled={r.dejaDetenu}
              onChange={() => basculer(r.attributionId)}
            />
            <span>
              {r.libelle} <span className="discret">({r.dejaDetenu ? 'il ou elle a déjà ce rôle' : r.portee})</span>
            </span>
          </label>
        ))}
      </fieldset>
    </FormulaireRubrique>
  )
}

/** Arrêt avant la date prévue : les rôles de l'intérim sont retirés tout de suite. */
function Arret({ interim: i, onFermer, onFait }: PropsFenetre) {
  const [motif, setMotif] = useState('')
  return (
    <FormulaireRubrique
      titre={`Arrêter l'intérim de ${i.absent} ?`}
      libelle="Arrêter l'intérim"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`/api/rh/interims/${i.demandeId}/fin`, { motif: motif.trim() })
        onFait(`Intérim de ${i.absent} arrêté.`)
      }}
    >
      <Intro icone="alerte" teinte="brique" titre={`${i.remplacant} perd tout de suite les accès de l'intérim`}>
        Le DG est prévenu et peut désigner une autre personne.
      </Intro>
      <label>
        <span>
          Motif <Requis />
        </span>
        <textarea required maxLength={500} rows={2} value={motif} onChange={(e) => setMotif(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}

/** Sur la demande de congé accordée d'un responsable : rappelle à la Direction générale l'intérim à prévoir. */
export function InterimDuConge({ demandeId }: { demandeId: number }) {
  const decide = useAuth().aPermission('RH_INTERIM_DESIGNER')
  const { donnees } = useDonnees<InterimVue[]>(decide ? '/api/rh/interims' : null)
  const i = donnees?.find((x) => x.demandeId === demandeId)
  if (!i) return null
  return (
    <p className={i.etat === null ? 'alerte alerte-attention' : 'alerte alerte-info'} role="note">
      {i.etat === null
        ? `${i.absent} est responsable : qui assure l'intérim ? `
        : i.remplacant
          ? `Intérim assuré par ${i.remplacant}. `
          : `Intérim : ${LIBELLES_ETAT_INTERIM[i.etat].toLowerCase()}. `}
      <Link to="/rh/interims">{i.peutDesigner && i.etat === null ? 'Désigner le remplaçant' : 'Voir les intérims'}</Link>
    </p>
  )
}
