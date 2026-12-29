import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, requete } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import ChoixListe from '../composants/ChoixListe.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { Intro } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import ChoixEntite from './ChoixEntite.tsx'
import FicheDossier from './FicheDossier.tsx'
import { DemandesDuDossier } from './DemandesModification.tsx'
import FormulaireAgent from './FormulaireAgent.tsx'
import { exerciceCourant } from './exercice.ts'
import {
  LIBELLES_CATEGORIE_PIECE,
  LIBELLES_MOTIF_DEPART,
  LIBELLES_STATUT_EMPLOI,
  type Bien,
  type CategoriePiece,
  type CompteVue,
  type DossierVue,
  type EntiteVue,
  type MotifDepart,
  type PeriodeVue,
  type PieceVue,
  type StatutEmploi,
  type TypeConge,
} from './types.ts'

type Fenetre = 'identite' | 'periode' | 'piece' | 'compte' | 'solde' | 'depart' | null

/** Dossier d'un agent pour le gestionnaire RH : identité, carrière, pièces, compte, soldes et départ. */
export default function PageDossier() {
  const { id } = useParams()
  const { aPermission } = useAuth()
  const { donnees: charge, erreur, recharger } = useDonnees<DossierVue>(`/api/rh/agents/${id}`)
  const [modifie, setModifie] = useState<DossierVue | null>(null)
  const [fenetre, setFenetre] = useState<Fenetre>(null)
  const [retrait, setRetrait] = useState<PieceVue | null>(null)
  const [periode, setPeriode] = useState<PeriodeVue | null>(null)
  const [periodeARetirer, setPeriodeARetirer] = useState<PeriodeVue | null>(null)
  const [versionPieces, setVersionPieces] = useState(0)
  const [versionSoldes, setVersionSoldes] = useState(0)
  const [versionDemandes, setVersionDemandes] = useState(0)
  const [message, setMessage] = useState<string | null>(null)

  const dossier = modifie && String(modifie.agent.id) === id ? modifie : charge
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!dossier) return <p className="chargement">Chargement…</p>
  const a = dossier.agent
  const gerer = dossier.modifiable && aPermission('RH_DOSSIER_GERER')
  // Droits à la DRH : le DRH supprime, les chefs de service RH modifient, le gestionnaire demande.
  const modifier = dossier.modifiable && aPermission('RH_DOSSIER_MODIFIER')
  const supprimer = dossier.modifiable && aPermission('RH_DOSSIER_SUPPRIMER')
  const proposer = !modifier && aPermission('RH_MODIFICATION_PROPOSER')
  const fermer = () => setFenetre(null)
  const mettreAJour = (d: DossierVue, texte?: string) => {
    setModifie(d)
    setFenetre(null)
    setMessage(texte ?? null)
  }
  // Bouton d'une rubrique, affiché seulement à qui gère le dossier.
  const bouton = (libelle: string, f: Fenetre) =>
    gerer ? (
      <button className="secondaire" onClick={() => setFenetre(f)}>
        {libelle}
      </button>
    ) : undefined

  return (
    <section>
      <div className="titre-page">
        <div>
          <nav className="fil-entite" aria-label="Fil d'Ariane">
            <Link to="/rh/personnel">Personnel</Link>
            <span>{a.matricule}</span>
          </nav>
          <h1 className="visuellement-cache">
            Dossier de {a.nom} {a.prenom}
          </h1>
        </div>
        <span className="discret petit">Consultation inscrite au journal d'audit</span>
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {(proposer || aPermission('RH_MODIFICATION_VALIDER')) && (
        <DemandesDuDossier agentId={a.id} version={versionDemandes} />
      )}

      <FicheDossier
        dossier={dossier}
        actionsEntete={
          gerer ? (
            <>
              <Link className="bouton bouton-secondaire" to={`/rh/personnel/${a.id}/badge`}>
                Badge
              </Link>
              {modifier && (
                <button className="secondaire" onClick={() => setFenetre('compte')}>
                  {a.compte ? 'Changer le compte relié' : 'Relier un compte'}
                </button>
              )}
              {a.statut !== 'SORTI' && (
                <button className="secondaire" onClick={() => setFenetre('depart')}>
                  {a.statut === 'ACTIF' ? 'Enregistrer un départ' : 'Suivre le départ'}
                </button>
              )}
            </>
          ) : undefined
        }
        versionPieces={versionPieces}
        versionSoldes={versionSoldes}
        photoModifiable={gerer}
        onPhotoModifiee={() => {
          setModifie(null)
          recharger()
        }}
        droits={{ gerer, modifier, supprimer, proposer }}
        onDossierModifie={async () =>
          mettreAJour(await api.get<DossierVue>(`/api/rh/agents/${a.id}`), 'Le dossier a été mis à jour avec cet événement.')
        }
        onDemande={() => {
          setMessage("Demande de modification envoyée : elle attend l'accord du DRH ou d'un chef de service RH.")
          setVersionDemandes((v) => v + 1)
        }}
        actionsIdentite={
          modifier ? (
            bouton('Modifier le dossier', 'identite')
          ) : proposer ? (
            <button className="secondaire" onClick={() => setFenetre('identite')}>
              Demander une modification
            </button>
          ) : undefined
        }
        actionsCarriere={bouton('Ajouter une période', 'periode')}
        actionsPeriode={
          modifier || proposer || supprimer
            ? (p) => (
                <>
                  {(modifier || proposer) && (
                    <button className="lien" onClick={() => setPeriode(p)}>
                      {modifier ? 'Modifier' : 'Demander une modification'}
                    </button>
                  )}{' '}
                  {supprimer && (
                    <button className="lien" onClick={() => setPeriodeARetirer(p)}>
                      Retirer
                    </button>
                  )}
                </>
              )
            : undefined
        }
        actionsPieces={bouton('Ajouter une pièce', 'piece')}
        actionsSoldes={modifier ? bouton('Ajuster un solde', 'solde') : undefined}
        actionsPiece={
          supprimer
            ? (p) => (
                <button className="lien" onClick={() => setRetrait(p)}>
                  Retirer
                </button>
              )
            : undefined
        }
      />

      {fenetre === 'identite' && (
        <FormulaireAgent
          agent={a}
          demande={!modifier}
          onFermer={fermer}
          onEnregistre={(d) => mettreAJour(d)}
          onDemande={() => {
            fermer()
            setMessage("Demande de modification envoyée : elle attend l'accord du DRH ou d'un chef de service RH.")
            setVersionDemandes((v) => v + 1)
          }}
        />
      )}
      {(fenetre === 'periode' || periode) && (
        <AjoutPeriode
          dossier={dossier}
          periode={periode ?? undefined}
          demande={!modifier}
          onFermer={() => {
            setPeriode(null)
            fermer()
          }}
          onFait={async (demandee) => {
            setPeriode(null)
            if (demandee) {
              fermer()
              setMessage("Demande de modification envoyée : elle attend l'accord du DRH ou d'un chef de service RH.")
              setVersionDemandes((v) => v + 1)
              return
            }
            mettreAJour(await api.get<DossierVue>(`/api/rh/agents/${a.id}`))
          }}
        />
      )}
      {periodeARetirer && (
        <Dialogue titre="Retirer cette période ?" onFermer={() => setPeriodeARetirer(null)} agrandissable={false}>
          <Intro
            icone="alerte"
            teinte="brique"
            titre={`Période du ${dateFr(periodeARetirer.dateDebut)} ${periodeARetirer.dateFin ? `au ${dateFr(periodeARetirer.dateFin)}` : '(en cours)'}`}
          >
            À retirer seulement si elle a été saisie par erreur. L'ancienneté sera recalculée.
          </Intro>
          <div className="actions">
            <button type="button" className="secondaire" onClick={() => setPeriodeARetirer(null)}>
              Annuler
            </button>
            <button
              type="button"
              onClick={async () => {
                await api.supprimer(`/api/rh/agents/${a.id}/periodes/${periodeARetirer.id}`)
                setPeriodeARetirer(null)
                mettreAJour(await api.get<DossierVue>(`/api/rh/agents/${a.id}`))
              }}
            >
              Retirer la période
            </button>
          </div>
        </Dialogue>
      )}
      {fenetre === 'piece' && (
        <AjoutPiece
          agentId={a.id}
          onFermer={fermer}
          onFait={() => {
            setVersionPieces((v) => v + 1)
            fermer()
          }}
        />
      )}
      {retrait && (
        <RetraitPiece
          agentId={a.id}
          piece={retrait}
          onFermer={() => setRetrait(null)}
          onFait={() => {
            setRetrait(null)
            setVersionPieces((v) => v + 1)
          }}
        />
      )}
      {fenetre === 'compte' && <LiaisonCompte dossier={dossier} onFermer={fermer} onFait={(d) => mettreAJour(d)} />}
      {fenetre === 'solde' && (
        <AjustementSolde
          agentId={a.id}
          onFermer={fermer}
          onFait={() => {
            setVersionSoldes((v) => v + 1)
            fermer()
          }}
        />
      )}
      {fenetre === 'depart' && (
        <Depart dossier={dossier} cloturer={modifier} annuler={supprimer} onFermer={fermer} onFait={mettreAJour} />
      )}
    </section>
  )
}

/** Message d'erreur d'une fenêtre. */
function Erreur({ texte }: { texte: string | null }) {
  return texte ? (
    <p className="alerte alerte-erreur" role="alert">
      {texte}
    </p>
  ) : null
}

/** Boutons « Annuler » et d'envoi d'une fenêtre. */
function Boutons({ onFermer, libelle, desactive }: { onFermer: () => void; libelle: string; desactive?: boolean }) {
  return (
    <div className="actions">
      <button type="button" className="secondaire" onClick={onFermer}>
        Annuler
      </button>
      <button type="submit" disabled={desactive}>
        {libelle}
      </button>
    </div>
  )
}

/** Ajout ou modification d'une période de service, ou demande de modification. */
function AjoutPeriode({
  dossier,
  periode,
  demande = false,
  onFermer,
  onFait,
}: {
  dossier: DossierVue
  periode?: PeriodeVue
  demande?: boolean
  onFermer: () => void
  onFait: (demandee?: boolean) => void
}) {
  const [statutEmploi, setStatutEmploi] = useState<StatutEmploi>(periode?.statutEmploi ?? dossier.agent.statutEmploi)
  const [dateDebut, setDateDebut] = useState(periode?.dateDebut ?? '')
  const [dateFin, setDateFin] = useState(periode?.dateFin ?? '')
  const [poste, setPoste] = useState(periode?.poste ?? '')
  const [directionId, setDirectionId] = useState<number | null>(periode?.directionId ?? null)
  const [acte, setActe] = useState(periode?.acte ?? '')
  const [erreur, setErreur] = useState<string | null>(null)
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      const corps = {
        statutEmploi,
        dateDebut,
        dateFin: dateFin || null,
        poste: poste || null,
        directionId,
        acte: acte || null,
        observations: periode?.observations ?? null,
      }
      if (periode && demande) {
        await api.post(`/api/rh/agents/${dossier.agent.id}/periodes/${periode.id}/demandes-modification`, {
          saisie: corps,
          motif: null,
        })
        onFait(true)
        return
      }
      if (periode) {
        await api.put(`/api/rh/agents/${dossier.agent.id}/periodes/${periode.id}?version=${periode.version}`, corps)
      } else {
        await api.post(`/api/rh/agents/${dossier.agent.id}/periodes`, corps)
      }
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue
      titre={periode ? (demande ? 'Demander une modification de la période' : 'Modifier la période de service') : 'Ajouter une période de service'}
      onFermer={onFermer}
    >
      <form onSubmit={enregistrer}>
        <Intro icone="frise" teinte="sarcelle">
          Chaque période de service (statut, poste, affectation, acte) compte dans l'ancienneté de l'agent.
        </Intro>
        <label>
          Statut
          <select value={statutEmploi} onChange={(e) => setStatutEmploi(e.target.value as StatutEmploi)}>
            {Object.entries(LIBELLES_STATUT_EMPLOI).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        <label>
          Du
          <input type="date" required value={dateDebut} onChange={(e) => setDateDebut(e.target.value)} />
        </label>
        <label>
          Au (vide si en cours)
          <input type="date" value={dateFin} onChange={(e) => setDateFin(e.target.value)} />
        </label>
        <label>
          Poste
          <input value={poste} onChange={(e) => setPoste(e.target.value)} />
        </label>
        {entites && (
          <ChoixEntite libelle="Affectation" entites={entites} valeur={directionId} onChange={setDirectionId} videAutorise />
        )}
        <label>
          Acte (nomination, contrat…)
          <input value={acte} onChange={(e) => setActe(e.target.value)} />
        </label>
        <Erreur texte={erreur} />
        <Boutons onFermer={onFermer} libelle={periode ? (demande ? 'Envoyer la demande' : 'Enregistrer') : 'Ajouter'} />
      </form>
    </Dialogue>
  )
}

/** Ajout d'une pièce au dossier. */
function AjoutPiece({ agentId, onFermer, onFait }: { agentId: number; onFermer: () => void; onFait: () => void }) {
  const [categorie, setCategorie] = useState<CategoriePiece>('IDENTITE')
  const [libelle, setLibelle] = useState('')
  const [dateDocument, setDateDocument] = useState('')
  const [reference, setReference] = useState('')
  const [fichier, setFichier] = useState<File | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    if (!fichier) return
    const donnees = new FormData()
    donnees.append('fichier', fichier)
    const params = new URLSearchParams({ categorie, libelle })
    if (dateDocument) params.set('dateDocument', dateDocument)
    if (reference.trim()) params.set('reference', reference.trim())
    try {
      await requete('POST', `/api/rh/agents/${agentId}/pieces?${params}`, donnees)
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Ajouter une pièce au dossier" onFermer={onFermer}>
      <form onSubmit={enregistrer}>
        <Intro icone="dossier" teinte="brique">
          Un PDF ou une photo (JPG, PNG) : pièce d'identité, diplôme, lettre, décision…
        </Intro>
        <label>
          Nature
          <select value={categorie} onChange={(e) => setCategorie(e.target.value as CategoriePiece)}>
            {Object.entries(LIBELLES_CATEGORIE_PIECE).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        <label>
          Intitulé
          <input required value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={200} />
        </label>
        <div className="grille-2">
          <label>
            Date du document
            <input type="date" value={dateDocument} onChange={(e) => setDateDocument(e.target.value)} />
          </label>
          <label>
            Référence (n° de lettre, de décision)
            <input value={reference} onChange={(e) => setReference(e.target.value)} maxLength={100} />
          </label>
        </div>
        <label>
          Fichier (PDF, ou photo JPEG ou PNG ; 10 Mo au plus)
          <input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" required onChange={(e) => setFichier(e.target.files?.[0] ?? null)} />
        </label>
        <Erreur texte={erreur} />
        <Boutons onFermer={onFermer} libelle="Ajouter" />
      </form>
    </Dialogue>
  )
}

/** Retrait d'une pièce, avec un motif ; elle n'est pas effacée. */
function RetraitPiece({
  agentId,
  piece,
  onFermer,
  onFait,
}: {
  agentId: number
  piece: PieceVue
  onFermer: () => void
  onFait: () => void
}) {
  const [motif, setMotif] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.post(`/api/rh/agents/${agentId}/pieces/${piece.id}/retrait`, { texte: motif })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre={`Retirer « ${piece.libelle} »`} onFermer={onFermer} agrandissable={false}>
      <form onSubmit={enregistrer}>
        <Intro icone="alerte" teinte="brique">
          La pièce n'est pas effacée : elle sort du dossier et le retrait est tracé.
        </Intro>
        <label>
          Motif du retrait
          <input required value={motif} onChange={(e) => setMotif(e.target.value)} maxLength={500} />
        </label>
        <Erreur texte={erreur} />
        <Boutons onFermer={onFermer} libelle="Retirer" />
      </form>
    </Dialogue>
  )
}

/** Lien entre le dossier et un compte de la plateforme. */
function LiaisonCompte({
  dossier,
  onFermer,
  onFait,
}: {
  dossier: DossierVue
  onFermer: () => void
  onFait: (d: DossierVue) => void
}) {
  const [q, setQ] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [compteId, setCompteId] = useState<number | null>(null)
  const { donnees: comptes, erreur: erreurComptes } = useDonnees<CompteVue[]>(`/api/rh/comptes-a-relier?q=${encodeURIComponent(q)}`)
  const relier = async (utilisateurId: number | null) => {
    try {
      onFait(await api.put<DossierVue>(`/api/rh/agents/${dossier.agent.id}/compte`, { utilisateurId }))
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Compte de la plateforme" onFermer={onFermer}>
      <Intro icone="cle" teinte="ambre">
        Relier le dossier au compte de l'agent lui permet de voir son dossier et de demander ses congés lui-même.
      </Intro>
      {dossier.agent.compte && (
        <p>
          Compte relié : <strong>{dossier.agent.compte}</strong>{' '}
          <button className="secondaire" onClick={() => relier(null)}>
            Délier
          </button>
        </p>
      )}
      <form
        onSubmit={(e) => {
          e.preventDefault()
          relier(compteId)
        }}
      >
        <ChoixListe
          libelle="Compte sans dossier"
          options={
            comptes?.map((c) => ({ id: c.id, libelle: `${c.nomComplet} (${c.identifiant})`, detail: c.direction })) ?? null
          }
          valeur={compteId}
          onChange={setCompteId}
          onRecherche={setQ}
          requis
          erreur={erreurComptes}
          consigne="Choisissez un compte dans la liste."
          vide="Aucun compte à relier."
        />
        <Erreur texte={erreur} />
        <div className="actions">
          <button type="submit">Relier</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Correction du solde de congé d'un agent, par type et par exercice. */
function AjustementSolde({ agentId, onFermer, onFait }: { agentId: number; onFermer: () => void; onFait: () => void }) {
  const { donnees: types } = useDonnees<TypeConge[]>('/api/rh/conges/types')
  const decomptes = types?.filter((t) => t.decompteSolde && t.actif) ?? []
  const [typeId, setTypeId] = useState<number | null>(null)
  const [exercice, setExercice] = useState(() => String(exerciceCourant()))
  const [acquis, setAcquis] = useState('')
  const [report, setReport] = useState('0')
  const [horsSiga, setHorsSiga] = useState('0')
  const [observations, setObservations] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const type = typeId ?? decomptes[0]?.id ?? null

  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.put(`/api/rh/agents/${agentId}/soldes`, {
        typeId: type,
        exercice: Number(exercice),
        joursAcquis: Number(acquis),
        joursReport: Number(report),
        joursPrisHorsSiga: Number(horsSiga),
        observations: observations || null,
      })
      onFait()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }
  return (
    <Dialogue titre="Ajuster un solde de congé" onFermer={onFermer}>
      <form onSubmit={enregistrer}>
        <Intro icone="plage" teinte="vert">
          Sans ajustement, l'agent acquiert le nombre de jours prévu pour le type de congé. L'exercice est désigné
          par l'année où il commence.
        </Intro>
        <label>
          Type
          <select value={type ?? ''} onChange={(e) => setTypeId(Number(e.target.value))}>
            {decomptes.map((t) => (
              <option key={t.id} value={t.id}>
                {t.libelle}
              </option>
            ))}
          </select>
        </label>
        <label>
          Exercice (année de début)
          <input type="number" required value={exercice} onChange={(e) => setExercice(e.target.value)} />
        </label>
        <label>
          Jours acquis
          <input type="number" min={0} required value={acquis} onChange={(e) => setAcquis(e.target.value)} />
        </label>
        <label>
          Jours reportés
          <input type="number" min={0} required value={report} onChange={(e) => setReport(e.target.value)} />
        </label>
        <label>
          Jours déjà pris hors SIGA (avant son démarrage)
          <input type="number" min={0} required value={horsSiga} onChange={(e) => setHorsSiga(e.target.value)} />
        </label>
        <label>
          Observations
          <input value={observations} onChange={(e) => setObservations(e.target.value)} maxLength={500} />
        </label>
        <Erreur texte={erreur} />
        <Boutons onFermer={onFermer} libelle="Enregistrer" />
      </form>
    </Dialogue>
  )
}

/** Départ de l'agent : ouverture, annulation ou clôture, avec les biens encore à rendre. */
function Depart({
  dossier,
  cloturer,
  annuler,
  onFermer,
  onFait,
}: {
  dossier: DossierVue
  cloturer: boolean
  annuler: boolean
  onFermer: () => void
  onFait: (d: DossierVue, message?: string) => void
}) {
  const a = dossier.agent
  const [date, setDate] = useState(aujourdhuiIso)
  const [motif, setMotif] = useState<MotifDepart>('DEMISSION')
  const [observations, setObservations] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const { donnees: biens } = useDonnees<Bien[]>(a.statut === 'DEPART_EN_COURS' ? `/api/rh/agents/${a.id}/depart/biens` : null)

  const agir = async (appel: () => Promise<DossierVue>, message?: string) => {
    setErreur(null)
    try {
      onFait(await appel(), message)
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  if (a.statut === 'ACTIF') {
    return (
      <Dialogue titre="Enregistrer un départ" onFermer={onFermer}>
        <form
          onSubmit={(e) => {
            e.preventDefault()
            agir(() => api.post<DossierVue>(`/api/rh/agents/${a.id}/depart`, { date, motif, observations: observations || null }))
          }}
        >
          <Intro icone="entree" teinte="ambre" titre={`${a.prenom} ${a.nom} quitte l'ARCA`}>
            Le dossier ne sera clos qu'après la restitution de tous les biens affectés à l'agent (matériel, mobilier,
            véhicule).
          </Intro>
          <label>
            Date du départ
            <input type="date" required value={date} onChange={(e) => setDate(e.target.value)} />
          </label>
          <label>
            Motif
            <select value={motif} onChange={(e) => setMotif(e.target.value as MotifDepart)}>
              {Object.entries(LIBELLES_MOTIF_DEPART).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
            {motif === 'RETRAITE' && (
              <span className="discret petit">
                58 ans et 60 mois cotisés ; dès 55 ans si l'agent l'a demandé (à noter dans « Paie et retraite »).
              </span>
            )}
            {motif === 'INCAPACITE' && (
              <span className="discret petit">
                Après le congé de longue durée, attestée par trois médecins, dont un désigné par la Direction de la
                Pension (décret du 9 octobre 2015, art. 20 et 21).
              </span>
            )}
          </label>
          <label>
            Observations
            <input value={observations} onChange={(e) => setObservations(e.target.value)} maxLength={500} />
          </label>
          <Erreur texte={erreur} />
          <Boutons onFermer={onFermer} libelle="Enregistrer le départ" />
        </form>
      </Dialogue>
    )
  }

  return (
    <Dialogue titre="Départ en cours" onFermer={onFermer}>
      <Intro icone="entree" teinte="ambre" titre={`Départ le ${dateFr(a.dateDepart)}`}>
        {a.motifDepart && LIBELLES_MOTIF_DEPART[a.motifDepart]}
      </Intro>
      <h3>Biens à restituer</h3>
      {biens && biens.length === 0 && <p className="alerte alerte-info">Aucun bien n'est plus affecté à l'agent.</p>}
      {biens && biens.length > 0 && (
        <ul>
          {biens.map((b) => (
            <li key={`${b.module}-${b.reference}`}>
              {b.libelle} ({b.module}, {b.reference})
            </li>
          ))}
        </ul>
      )}
      <Erreur texte={erreur} />
      <div className="actions">
        {annuler && (
          <button className="secondaire" onClick={() => agir(() => api.post<DossierVue>(`/api/rh/agents/${a.id}/depart/annulation`))}>
            Annuler le départ
          </button>
        )}
        <button
          hidden={!cloturer}
          disabled={!biens || biens.length > 0}
          onClick={() =>
            agir(
              () => api.post<DossierVue>(`/api/rh/agents/${a.id}/depart/cloture`),
              "Départ clôturé. L'administrateur de la plateforme a été prévenu pour désactiver le compte.",
            )
          }
        >
          Clôturer le départ
        </button>
      </div>
    </Dialogue>
  )
}
