import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import { DecisionSurPapier, DialogueDecisionPapier } from './DecisionPapier.tsx'
import { decisionDe } from './decisionPapier.ts'
import { ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import {
  enCours,
  LIBELLES_ETAT_DEMANDE,
  places,
  type DemandePoste,
  type EtatDemandePoste,
  type Recrutement,
  type TableauPostes,
} from './postes.ts'
import type { EntiteVue } from './types.ts'

const PASTILLES: Record<EtatDemandePoste, string> = {
  DEMANDEE: 'pastille-attente',
  VERIFIEE: 'pastille-attente',
  ACCORDEE: 'pastille-bleue',
  REFUSEE: 'pastille-brique',
  POURVUE: 'pastille-verte',
}

type Action = 'verifier' | 'refuserRh' | 'accorder' | 'refuser' | 'reviser' | 'omrh' | 'retenir' | 'retirer' | 'modifier' | 'papier'

/** Demandes de poste : la direction demande, la RH vérifie, le DG décide, la RH pourvoit. */
export default function DemandesPoste({
  posteDemande,
  onFermerDemande,
}: {
  /** Poste pour lequel ouvrir aussitôt une demande. */
  posteDemande: number | null
  onFermerDemande: () => void
}) {
  const { aPermission } = useAuth()
  const peutDemander = aPermission('RH_POSTE_DEMANDER')
  const { donnees, erreur, recharger } = useDonnees<DemandePoste[]>('/api/rh/demandes-poste')
  const [closes, setCloses] = useState(false)
  const [nouvelle, setNouvelle] = useState(false)
  const [action, setAction] = useState<{ demande: DemandePoste; quoi: Action } | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)

  const fermer = () => {
    setAction(null)
    setNouvelle(false)
  }
  const fait = (texte: string) => {
    fermer()
    setEchec(null)
    setMessage(texte)
    recharger()
  }
  const reserver = async (d: DemandePoste, oui: boolean) => {
    try {
      await api.post(`/api/rh/demandes-poste/${d.id}/reserve`, { reserver: oui })
      fait(oui ? 'Demande réservée.' : 'Demande rendue.')
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  const visibles = donnees?.filter((d) => enCours(d) !== closes) ?? []
  return (
    <>
      <p className="discret">
        La direction demande de pourvoir ou de créer un poste. La RH vérifie et propose un recrutement interne ou externe.
        La Direction générale décide.
      </p>
      <div className="barre-actions">
        <button className={closes ? 'secondaire' : ''} aria-pressed={!closes} onClick={() => setCloses(false)}>
          En cours{donnees && ` (${donnees.filter(enCours).length})`}
        </button>
        <button className={closes ? '' : 'secondaire'} aria-pressed={closes} onClick={() => setCloses(true)}>
          Terminées{donnees && ` (${donnees.filter((d) => !enCours(d)).length})`}
        </button>
        {peutDemander && <button onClick={() => setNouvelle(true)}>Nouvelle demande de poste</button>}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {(erreur || echec) && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur ?? echec}
        </p>
      )}
      {donnees && visibles.length === 0 && (
        <div className="etat-vide">
          <strong>{closes ? 'Aucune demande terminée.' : 'Aucune demande en cours.'}</strong>
        </div>
      )}
      {visibles.map((d) => (
        <Carte key={d.id} demande={d} onAction={(quoi) => setAction({ demande: d, quoi })} onReserver={(oui) => reserver(d, oui)} />
      ))}
      {(nouvelle || (posteDemande !== null && peutDemander) || action?.quoi === 'modifier') && (
        <FormulaireDemande
          key={posteDemande}
          demande={action?.demande ?? null}
          posteInitial={posteDemande}
          onFermer={() => {
            fermer()
            onFermerDemande()
          }}
          onFait={(texte) => {
            fait(texte)
            onFermerDemande()
          }}
        />
      )}
      {action?.quoi === 'papier' && action.demande.actions.papier && (
        <DialogueDecisionPapier
          interimaire={action.demande.actions.papier}
          url={`/api/rh/demandes-poste/${action.demande.id}`}
          objet={`${action.demande.intitule}, ${action.demande.direction} : ${places(action.demande.nombre)}`}
          onFermer={fermer}
          onFait={() => fait('Décision enregistrée : la direction est prévenue.')}
        />
      )}
      {action && action.quoi !== 'modifier' && action.quoi !== 'papier' && (
        <Etape key={action.quoi} demande={action.demande} quoi={action.quoi} onFermer={fermer} onFait={fait} />
      )}
    </>
  )
}

/** Une demande : ce qui est demandé, les réponses déjà données et les actions possibles. */
function Carte({
  demande: d,
  onAction,
  onReserver,
}: {
  demande: DemandePoste
  onAction: (quoi: Action) => void
  onReserver: (oui: boolean) => void
}) {
  const a = d.actions
  return (
    <article className="carte-demande" aria-label={`Demande : ${d.intitule}, ${d.direction}`}>
      <header className="carte-demande-entete">
        <div>
          <h2>
            {d.intitule}
            <span className="pastille pastille-grise">
              {d.nature === 'CREER' ? 'Création' : 'Poste à pourvoir'}, {places(d.nombre)}
            </span>
          </h2>
          <span className="discret">
            {d.direction} · Demandé par {d.demandeePar} le {dateHeureFr(d.demandeeLe)}
          </span>
        </div>
        <span className={`pastille ${PASTILLES[d.etat]}`}>
          {d.reserveePar && d.etat === 'VERIFIEE' ? `Réservée au DG : ${d.reserveePar}` : LIBELLES_ETAT_DEMANDE[d.etat]}
        </span>
      </header>
      <dl className="details-demande-poste">
        <dt>Motif</dt>
        <dd className="texte-multiligne">{d.motif}</dd>
        <dt>Profil recherché</dt>
        <dd className="texte-multiligne">{d.profil}</dd>
        {d.recrutement && (
          <>
            <dt>Vérification de la RH</dt>
            <dd>
              Recrutement {d.recrutement === 'INTERNE' ? 'interne' : 'externe'}.{' '}
              {d.budgetPrevu ? (
                "L'argent est prévu au budget."
              ) : (
                <strong className="texte-erreur">L'argent n'est pas prévu au budget.</strong>
              )}
              {d.avisRh && <div className="texte-multiligne">{d.avisRh}</div>}
              <div className="discret">
                {d.verifieePar}, le {dateHeureFr(d.verifieeLe)}
              </div>
            </dd>
          </>
        )}
        {(d.decideA || d.motifRefus) && (
          <>
            <dt>{d.decideA ? decisionDe(d.decideA) : 'Réponse de la RH'}</dt>
            <dd>
              {d.motifRefus ? `Refusée : ${d.motifRefus}` : 'Accordée'}
              {d.motifRevision && !d.motifRefus && <div>Décision du DGA revue : {d.motifRevision}</div>}
              <div className="discret">
                {d.papier ? (
                  <DecisionSurPapier papier={d.papier} url={`/api/rh/demandes-poste/${d.id}`} />
                ) : (
                  <>
                    {d.decidePar ?? d.verifieePar}, le {dateHeureFr(d.decideLe ?? d.verifieeLe)}
                  </>
                )}
              </div>
            </dd>
          </>
        )}
        {(d.omrhLe || a.transmettre) && (
          <>
            <dt>Envoi à l'OMRH</dt>
            <dd>
              {d.omrhLe
                ? `Le ${dateFr(d.omrhLe)}${d.omrhReference ? `, référence ${d.omrhReference}` : ''}`
                : d.recrutement === 'EXTERNE'
                  ? 'À faire avant de recruter'
                  : 'Pas encore noté'}
            </dd>
          </>
        )}
        {d.retenus.length > 0 && (
          <>
            <dt>{d.retenus.length > 1 ? 'Personnes retenues' : 'Personne retenue'}</dt>
            <dd>
              {d.retenus.join(', ')}
              {d.etat === 'ACCORDEE' && ` (${d.retenus.length} sur ${d.nombre})`}
            </dd>
          </>
        )}
      </dl>
      <div className="actions">
        {a.modifier && (
          <>
            <button className="lien" onClick={() => onAction('retirer')}>
              Retirer la demande
            </button>
            <button className="secondaire" onClick={() => onAction('modifier')}>
              Modifier
            </button>
          </>
        )}
        {a.verifier && (
          <>
            <button className="secondaire bouton-danger" onClick={() => onAction('refuserRh')}>
              Refuser
            </button>
            <button onClick={() => onAction('verifier')}>Vérifier</button>
          </>
        )}
        {a.reserver && (
          <button className="lien" onClick={() => onReserver(true)}>
            Me réserver la demande
          </button>
        )}
        {a.leverReserve && (
          <button className="lien" onClick={() => onReserver(false)}>
            Ne plus me la réserver
          </button>
        )}
        {a.decider && (
          <>
            <button className="secondaire bouton-danger" onClick={() => onAction('refuser')}>
              Refuser
            </button>
            <button onClick={() => onAction('accorder')}>Accorder</button>
          </>
        )}
        {a.papier && <button onClick={() => onAction('papier')}>Enregistrer la décision signée sur papier</button>}
        {a.reviser && (
          <button className="lien" onClick={() => onAction('reviser')}>
            {d.etat === 'ACCORDEE' ? 'Refuser finalement' : 'Accorder finalement'}
          </button>
        )}
        {a.transmettre && (
          <button className={a.pourvoir ? 'lien' : ''} onClick={() => onAction('omrh')}>
            {d.omrhLe ? "Corriger l'envoi à l'OMRH" : "Noter l'envoi à l'OMRH"}
          </button>
        )}
        {a.pourvoir && <button onClick={() => onAction('retenir')}>Enregistrer la personne retenue</button>}
      </div>
    </article>
  )
}

/** Demande de la direction : pourvoir un poste vacant ou bientôt libre, ou créer un poste. */
function FormulaireDemande({
  demande,
  posteInitial,
  onFermer,
  onFait,
}: {
  demande: DemandePoste | null
  posteInitial: number | null
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const [nature, setNature] = useState<DemandePoste['nature']>(demande?.nature ?? 'POURVOIR')
  const [poste, setPoste] = useState(String(demande?.postePrevuId ?? posteInitial ?? ''))
  const [directionId, setDirectionId] = useState<number | null>(demande?.directionId ?? null)
  const [intitule, setIntitule] = useState(demande?.intitule ?? '')
  const [nombre, setNombre] = useState(String(demande?.nombre ?? 1))
  const [motif, setMotif] = useState(demande?.motif ?? '')
  const [profil, setProfil] = useState(demande?.profil ?? '')
  const { donnees: tableau } = useDonnees<TableauPostes>('/api/rh/postes')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/demandes-poste/entites')
  const miennes = new Set(entites?.map((e) => e.id))
  const postes = tableau?.lignes.filter(
    (l) => l.id !== null && miennes.has(l.directionId) && (l.vacants + l.bientotLibres > 0 || String(l.id) === poste),
  )
  return (
    <FormulaireRubrique
      titre={demande ? 'Modifier la demande de poste' : 'Demander un poste'}
      libelle={demande ? 'Enregistrer' : 'Envoyer à la RH'}
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        const creer = nature === 'CREER'
        const corps = {
          nature,
          postePrevuId: creer ? null : Number(poste),
          directionId: creer ? directionId : null,
          intitule: creer ? intitule.trim() : null,
          nombre: Number(nombre),
          motif: motif.trim(),
          profil: profil.trim(),
          version: demande?.version ?? null,
        }
        if (demande) await api.put(`/api/rh/demandes-poste/${demande.id}`, corps)
        else await api.post('/api/rh/demandes-poste', corps)
        onFait(demande ? 'Demande modifiée.' : 'Demande envoyée à la RH, qui va la vérifier.')
      }}
    >
      <div className="choix-origine" role="radiogroup" aria-label="Nature de la demande">
        {(
          [
            ['POURVOIR', 'Pourvoir un poste', 'Le poste est prévu, et vacant ou bientôt libre.'],
            ['CREER', 'Créer un poste', "Le poste s'ajoute aux postes prévus si la Direction générale l'accorde."],
          ] as const
        ).map(([valeur, titre, aide]) => (
          <label key={valeur} className={`carte-choix${nature === valeur ? ' carte-choix-active' : ''}`}>
            <input type="radio" name="nature" checked={nature === valeur} onChange={() => setNature(valeur)} />
            <strong>{titre}</strong>
            <span className="discret">{aide}</span>
          </label>
        ))}
      </div>
      {nature === 'POURVOIR' ? (
        <label>
          <span>
            Poste à pourvoir <Requis />
          </span>
          <select required value={poste} onChange={(e) => setPoste(e.target.value)}>
            <option value="">{postes?.length === 0 ? 'Aucun poste vacant dans votre direction' : '— Choisir —'}</option>
            {postes?.map((l) => (
              <option key={l.id} value={l.id!}>
                {l.intitule}, {l.direction} ({l.vacants} vacante{l.vacants > 1 && 's'}
                {l.bientotLibres > 0 && `, ${l.bientotLibres} bientôt libre${l.bientotLibres > 1 ? 's' : ''}`})
              </option>
            ))}
          </select>
        </label>
      ) : (
        <>
          {entites && (
            <ChoixEntite libelle="Direction ou service" entites={entites} valeur={directionId} onChange={setDirectionId} />
          )}
          <label>
            <span>
              Intitulé du poste <Requis />
            </span>
            <input required maxLength={150} value={intitule} onChange={(e) => setIntitule(e.target.value)} />
          </label>
        </>
      )}
      <label>
        <span>
          Nombre de places <Requis />
        </span>
        <input type="number" required min={1} max={99} value={nombre} onChange={(e) => setNombre(e.target.value)} />
      </label>
      <label>
        <span>
          Motif <Requis />
        </span>
        <textarea required maxLength={1000} rows={3} value={motif} onChange={(e) => setMotif(e.target.value)} />
      </label>
      <label>
        <span>
          Profil recherché <Requis />
        </span>
        <textarea
          required
          maxLength={1000}
          rows={3}
          placeholder="Formation, expérience, compétences"
          value={profil}
          onChange={(e) => setProfil(e.target.value)}
        />
      </label>
    </FormulaireRubrique>
  )
}

/** Réponse à une étape de la demande. */
function Etape({
  demande: d,
  quoi,
  onFermer,
  onFait,
}: {
  demande: DemandePoste
  quoi: Exclude<Action, 'modifier' | 'papier'>
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const [texte, setTexte] = useState(quoi === 'omrh' ? (d.omrhReference ?? '') : '')
  const [recrutement, setRecrutement] = useState<Recrutement | ''>('')
  const [budget, setBudget] = useState('')
  const [le, setLe] = useState(d.omrhLe ?? aujourdhuiIso())
  const [agentId, setAgentId] = useState<number | null>(null)
  const { donnees: candidats } = useDonnees<{ id: number; nom: string; matricule: string; dateEntree: string }[]>(
    quoi === 'retenir' ? `/api/rh/demandes-poste/${d.id}/candidats` : null,
  )
  const url = `/api/rh/demandes-poste/${d.id}`
  const objet = `${d.intitule}, ${d.direction}`

  if (quoi === 'retirer') {
    return (
      <ConfirmationRetrait
        titre="Retirer cette demande ?"
        objet={objet}
        onFermer={onFermer}
        retirer={async () => {
          await api.supprimer(url)
          onFait('Demande retirée.')
        }}
      >
        La RH ne la verra plus.
      </ConfirmationRetrait>
    )
  }

  const motif = (
    <label>
      <span>
        Motif <Requis />
      </span>
      <textarea required maxLength={500} rows={3} value={texte} onChange={(e) => setTexte(e.target.value)} />
    </label>
  )
  const etapes = {
    verifier: {
      titre: 'Vérifier la demande',
      libelle: 'Transmettre à la Direction générale',
      intro:
        d.nature === 'CREER'
          ? "Le poste n'est pas encore prévu : il le sera si la Direction générale accorde la création."
          : 'SIGA a contrôlé que le poste est prévu, et vacant ou bientôt libre.',
      envoyer: async () => {
        await api.post(`${url}/verification`, {
          accepter: true,
          recrutement,
          budgetPrevu: budget === 'oui',
          avis: texte.trim() || null,
        })
        onFait('Demande vérifiée : la Direction générale est prévenue.')
      },
      champs: (
        <>
          <label>
            <span>
              Recrutement proposé <Requis />
            </span>
            <select required value={recrutement} onChange={(e) => setRecrutement(e.target.value as Recrutement)}>
              <option value="">— Choisir —</option>
              <option value="INTERNE">Interne : mutation ou promotion d'un agent de l'ARCA</option>
              <option value="EXTERNE">Externe : personne extérieure à l'ARCA</option>
            </select>
          </label>
          <label>
            <span>
              L'argent est-il prévu au budget ? <Requis />
            </span>
            <select required value={budget} onChange={(e) => setBudget(e.target.value)}>
              <option value="">— Choisir —</option>
              <option value="oui">Oui</option>
              <option value="non">Non</option>
            </select>
          </label>
          <label>
            Avis de la RH
            <textarea maxLength={500} rows={3} value={texte} onChange={(e) => setTexte(e.target.value)} />
          </label>
        </>
      ),
    },
    refuserRh: {
      titre: 'Refuser la demande',
      libelle: 'Refuser',
      intro: 'La demande s\'arrête ici. Le demandeur recevra ce motif.',
      envoyer: async () => {
        await api.post(`${url}/verification`, { accepter: false, avis: texte.trim() })
        onFait('Demande refusée.')
      },
      champs: motif,
    },
    accorder: {
      titre: 'Accorder la demande ?',
      libelle: 'Accorder',
      intro:
        d.nature === 'CREER'
          ? `${places(d.nombre)} s'ajouteront aux postes prévus, et la RH pourra recruter.`
          : 'La RH pourra commencer le recrutement.',
      envoyer: async () => {
        await api.post(`${url}/decision`, { accorder: true, motifRefus: null })
        onFait('Demande accordée : la direction et la RH sont prévenues.')
      },
      champs: null,
    },
    refuser: {
      titre: 'Refuser la demande ?',
      libelle: 'Refuser',
      intro: 'La direction et la RH recevront ce motif.',
      envoyer: async () => {
        await api.post(`${url}/decision`, { accorder: false, motifRefus: texte.trim() })
        onFait('Demande refusée.')
      },
      champs: motif,
    },
    reviser: {
      titre: 'Revenir sur la décision du DGA ?',
      libelle: d.etat === 'ACCORDEE' ? 'Refuser la demande' : 'Accorder la demande',
      intro: 'La direction, la RH et le DGA seront prévenus.',
      envoyer: async () => {
        await api.post(`${url}/revision`, { motif: texte.trim() })
        onFait('Décision revue.')
      },
      champs: motif,
    },
    omrh: {
      titre: "Envoi du besoin à l'OMRH",
      libelle: 'Enregistrer',
      intro:
        "Le besoin en personnel est communiqué à l'OMRH avant le recrutement (décret du 17 mai 2005, art. 55 ; arrêté du 2 avril 2013, art. 14).",
      envoyer: async () => {
        await api.post(`${url}/omrh`, { le, reference: texte.trim() || null })
        onFait("Envoi à l'OMRH enregistré.")
      },
      champs: (
        <>
          <label>
            <span>
              Date d'envoi <Requis />
            </span>
            <input type="date" required max={aujourdhuiIso()} value={le} onChange={(e) => setLe(e.target.value)} />
          </label>
          <label>
            Référence de la lettre
            <input maxLength={150} value={texte} onChange={(e) => setTexte(e.target.value)} />
          </label>
        </>
      ),
    },
    retenir: {
      titre: 'Enregistrer la personne retenue',
      libelle: 'Enregistrer',
      intro: `${
        d.recrutement === 'INTERNE' ? "Mettez d'abord à jour le dossier de l'agent" : "Créez d'abord le dossier de la personne"
      } : poste «\u00a0${d.intitule}\u00a0», ${d.direction}. Son nom apparaît ensuite dans cette liste.`,
      envoyer: async () => {
        await api.post(`${url}/retenus`, { agentId })
        onFait('Personne retenue enregistrée.')
      },
      champs: (
        <ChoixListe
          libelle="Agent"
          options={
            candidats?.map((c) => ({ id: c.id, libelle: c.nom, detail: `${c.matricule}, entré le ${dateFr(c.dateEntree)}` })) ?? null
          }
          valeur={agentId}
          onChange={setAgentId}
          requis
          vide="Aucun dossier n'indique encore ce poste."
        />
      ),
    },
  }[quoi]

  return (
    <FormulaireRubrique titre={etapes.titre} libelle={etapes.libelle} demande={false} onFermer={onFermer} envoyer={etapes.envoyer}>
      <Intro icone="mallette" teinte={etapes.champs === motif ? 'brique' : 'bleu'} titre={objet}>
        {etapes.intro}
      </Intro>
      {etapes.champs}
    </FormulaireRubrique>
  )
}
