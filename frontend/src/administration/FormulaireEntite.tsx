import { useMemo, useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { NoteRequis, Requis, Intro } from '../composants/Formulaire.tsx'
import Icone from '../composants/Icone.tsx'
import Photo from '../composants/Photo.tsx'
import type { ResponsableVue } from '../organigramme/PageOrganigrammeArca.tsx'
import { aujourdhuiIso, messageErreur, useDonnees } from '../composants/outils.ts'
import { apercuCode, chemin, titreResponsable } from './codeEntite.ts'
import {
  accueilleDesComptes,
  estFixe,
  LIBELLES_DEPARTEMENT,
  LIBELLES_NOUVEAU,
  LIBELLES_TYPE,
  typesParents,
  type Departement,
  type DirectionVue,
  type PageVue,
  type TypeDirection,
  type UtilisateurVue,
} from './types.ts'

export type Edition =
  | { mode: 'creation'; parent: DirectionVue; type: TypeDirection }
  | { mode: 'modification'; direction: DirectionVue }
  | { mode: 'retrait'; direction: DirectionVue }


/** Profondeur sous la DG : 1 direction ou unité, 2 service, 3 section. */
function niveau(type: TypeDirection): number {
  return type === 'SERVICE' ? 2 : type === 'SECTION' ? 3 : type === 'DIRECTION' || type === 'UNITE' || type === 'CELLULE' ? 1 : 0
}

/** Niveaux proposés dans le formulaire, avec la qualité de leur responsable. */
const NIVEAUX: { type: TypeDirection; aide: string }[] = [
  { type: 'DIRECTION', aide: 'dirigée par un directeur' },
  { type: 'UNITE', aide: 'dirigée par un coordonnateur' },
  { type: 'CELLULE', aide: 'dirigée par un responsable de cellule' },
  { type: 'SERVICE', aide: 'dirigé par un chef de service' },
  { type: 'SECTION', aide: 'dirigée par un chef de section' },
]

/** Création, modification ou retrait d'une entité de l'organigramme. */
export default function FormulaireEntite({
  edition,
  directions,
  photos,
  onFermer,
  onEnregistre,
}: {
  edition: Edition
  directions: DirectionVue[]
  /** Responsables connus (photo), par identifiant de compte. */
  photos?: Map<number, ResponsableVue>
  onFermer: () => void
  onEnregistre: () => void
}) {
  if (edition.mode === 'retrait') {
    return (
      <RetraitEntite
        direction={edition.direction}
        directions={directions}
        onFermer={onFermer}
        onEnregistre={onEnregistre}
      />
    )
  }
  return (
    <SaisieEntite
      edition={edition}
      directions={directions}
      photos={photos}
      onFermer={onFermer}
      onEnregistre={onEnregistre}
    />
  )
}

/** Formulaire de création ou de modification d'une entité. */
function SaisieEntite({
  edition,
  directions,
  photos,
  onFermer,
  onEnregistre,
}: {
  edition: Exclude<Edition, { mode: 'retrait' }>
  directions: DirectionVue[]
  photos?: Map<number, ResponsableVue>
  onFermer: () => void
  onEnregistre: () => void
}) {
  const existante = edition.mode === 'modification' ? edition.direction : null
  const [code, setCode] = useState(existante?.code ?? '')
  const [libelle, setLibelle] = useState(existante?.libelle ?? '')
  const [sigle, setSigle] = useState(existante?.sigle ?? '')
  const [type, setType] = useState<TypeDirection>(
    existante ? existante.type : edition.mode === 'creation' ? edition.type : 'DIRECTION',
  )
  const [parentId, setParentId] = useState<number | null>(
    edition.mode === 'creation' ? edition.parent.id : (existante?.parentId ?? null),
  )
  const [departement, setDepartement] = useState<Departement | null>(existante?.departement ?? null)
  const [localite, setLocalite] = useState(existante?.localite ?? '')
  const [responsableId, setResponsableId] = useState<number | null>(existante?.responsableId ?? null)
  const [adjointId, setAdjointId] = useState<number | null>(existante?.adjointId ?? null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  const parId = useMemo(() => new Map(directions.map((d) => [d.id, d])), [directions])
  const fixe = estFixe(type)
  const niveauxParents = fixe ? [] : typesParents(type)
  // Une entité ne se rattache ni à elle-même ni à l'une de ses entités rattachées.
  const dansSonSousArbre = (d: DirectionVue) =>
    existante !== null && chemin(d, parId).some((x) => x.id === existante.id)
  const parentsPossibles = directions
    .filter((d) => d.actif && niveauxParents.includes(d.type) && !dansSonSousArbre(d))
    .sort((a, b) => a.libelle.localeCompare(b.libelle, 'fr'))
  const parent = parentId === null ? null : (parId.get(parentId) ?? null)

  // Changement de niveau (service promu direction…) : le code est recalculé s'il est laissé vide.
  const changeDeNiveau = existante !== null && niveau(type) !== niveau(existante.type)
  const codeAutomatique = edition.mode === 'creation' || changeDeNiveau
  const codePropose =
    codeAutomatique && !code ? apercuCode(type, libelle, sigle, parent, directions, existante?.id) : ''

  const changerType = (t: TypeDirection) => {
    setType(t)
    if (existante) setCode(niveau(t) !== niveau(existante.type) ? '' : existante.code)
    const valides = directions.filter((d) => d.actif && typesParents(t).includes(d.type) && !dansSonSousArbre(d))
    if (!valides.some((d) => d.id === parentId)) setParentId(valides[0]?.id ?? null)
  }

  // Le responsable se choisit parmi les comptes actifs rattachés à l'entité.
  const { donnees: agents } = useDonnees<PageVue<UtilisateurVue>>(
    existante && accueilleDesComptes(type)
      ? `/api/utilisateurs?directionId=${existante.id}&statut=ACTIF&taille=100`
      : null,
  )
  const responsable = agents?.elements.find((a) => a.id === responsableId) ?? null

  // Enregistre l'entité ; en cas d'erreur, la fenêtre reste ouverte avec la saisie.
  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setEnCours(true)
    try {
      const corps = {
        code,
        libelle,
        sigle,
        type,
        parentId,
        responsableId,
        adjointId,
        departement,
        localite,
        version: existante?.version,
      }
      if (existante) await api.put(`/api/directions/${existante.id}`, corps)
      else await api.post('/api/directions', corps)
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
      setEnCours(false)
    }
  }

  const titre = existante ? `Modifier « ${existante.libelle} »` : LIBELLES_NOUVEAU[type]
  const cheminParent = parent ? chemin(parent, parId) : []

  return (
    <Dialogue titre={titre} onFermer={onFermer} grande>
      <form onSubmit={soumettre} className="formulaire-entite">
        <NoteRequis />

        <fieldset className="section-formulaire teinte-bleu">
          <legend>
            <span className="vignette vignette-petite" aria-hidden="true">
              <Icone nom="etiquette" taille={16} />
            </span>
            Identification
          </legend>
          <label>
            <span>
              Libellé
              <Requis />
            </span>
            <input
              value={libelle}
              onChange={(e) => setLibelle(e.target.value)}
              maxLength={150}
              required
              autoFocus
              placeholder="Ex. : Direction administrative et financière"
            />
          </label>
          <div className="grille-2">
            <label>
              Sigle
              <input value={sigle} onChange={(e) => setSigle(e.target.value)} maxLength={20} placeholder="Ex. : DAF" />
              <span className="aide">Facultatif. Affiché à côté du libellé.</span>
            </label>
            <label>
              <span>Code{!codeAutomatique && <Requis />}</span>
              <input
                className="champ-code"
                value={code}
                onChange={(e) => setCode(e.target.value.toUpperCase())}
                maxLength={20}
                placeholder={codeAutomatique ? 'Automatique' : undefined}
                required={!codeAutomatique}
              />
              {codeAutomatique ? (
                <span className="aide">
                  {codePropose ? (
                    <>
                      Laissé vide, il sera : <code className="code-entite">{codePropose}</code>
                    </>
                  ) : (
                    'Laissez vide : numéroté automatiquement selon le niveau (DIR-01, DIR-01-S01…).'
                  )}
                </span>
              ) : (
                <span className="aide">Identifiant court, unique dans l'organigramme.</span>
              )}
            </label>
          </div>
        </fieldset>

        <fieldset className="section-formulaire teinte-violet">
          <legend>
            <span className="vignette vignette-petite" aria-hidden="true">
              <Icone nom="frise" taille={16} />
            </span>
            Place dans l'organigramme
          </legend>
          {existante && !fixe && (
            <div className="choix-niveau" role="radiogroup" aria-label="Niveau">
              {NIVEAUX.map((n) => (
                <label key={n.type} className={`carte-choix${type === n.type ? ' carte-choix-active' : ''}`}>
                  <input
                    type="radio"
                    name="niveau"
                    value={n.type}
                    checked={type === n.type}
                    onChange={() => changerType(n.type)}
                  />
                  <span className={`pastille pastille-${n.type.toLowerCase()}`}>{LIBELLES_TYPE[n.type]}</span>
                  <span className="aide">{n.aide}</span>
                </label>
              ))}
            </div>
          )}
          {changeDeNiveau && (
            <p className="alerte alerte-attention">
              Les entités rattachées changent de niveau avec elle (les sections d'un service promu direction deviennent
              ses services). Agents, données et historique restent attachés.
            </p>
          )}
          {fixe ? (
            <p className="aide">
              {type === 'DIRECTION_GENERALE'
                ? "La Direction générale rend compte au Conseil d'administration ; elle ne se déplace pas."
                : "Le Conseil d'administration est au sommet de l'organigramme."}
            </p>
          ) : (
            <label>
              <span>
                Rattachement
                <Requis />
              </span>
              <select value={parentId ?? ''} onChange={(e) => setParentId(Number(e.target.value))} required>
                {parentsPossibles.length === 0 && <option value="">Aucune entité possible</option>}
                {niveauxParents.map((t) => {
                  const options = parentsPossibles.filter((p) => p.type === t)
                  if (options.length === 0) return null
                  return (
                    <optgroup key={t} label={LIBELLES_TYPE[t]}>
                      {options.map((p) => (
                        <option key={p.id} value={p.id}>
                          {p.libelle} ({p.code})
                        </option>
                      ))}
                    </optgroup>
                  )
                })}
              </select>
            </label>
          )}
          {cheminParent.length > 0 && (
            <nav className="fil-entite" aria-label="Position">
              {cheminParent.map((x) => (
                <span key={x.id}>{x.sigle || x.code}</span>
              ))}
              <strong>{libelle || LIBELLES_TYPE[type]}</strong>
            </nav>
          )}
        </fieldset>

        <fieldset className="section-formulaire teinte-sarcelle">
          <legend>
            <span className="vignette vignette-petite" aria-hidden="true">
              <Icone nom="lieu" taille={16} />
            </span>
            Implantation
          </legend>
          <div className="grille-2">
            <label>
              Département
              <select
                value={departement ?? ''}
                onChange={(e) => setDepartement(e.target.value ? (e.target.value as Departement) : null)}
              >
                <option value="">Comme l'entité de rattachement</option>
                {(Object.keys(LIBELLES_DEPARTEMENT) as Departement[]).map((dep) => (
                  <option key={dep} value={dep}>
                    {LIBELLES_DEPARTEMENT[dep]}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Ville ou commune
              <input
                value={localite}
                onChange={(e) => setLocalite(e.target.value)}
                maxLength={100}
                disabled={!departement}
                placeholder={departement ? 'Ex. : Cap-Haïtien' : 'Choisir d’abord un département'}
              />
            </label>
          </div>
        </fieldset>

        <fieldset className="section-formulaire teinte-ambre">
          <legend>
            <span className="vignette vignette-petite" aria-hidden="true">
              <Icone nom="personne" taille={16} />
            </span>
            {titreResponsable(type)}
          </legend>
          {!accueilleDesComptes(type) ? (
            <p className="aide">Les membres du conseil n'ont pas de compte sur la plateforme.</p>
          ) : !existante ? (
            <p className="aide">
              Le responsable se désigne une fois l'entité créée et des agents rattachés : revenez ensuite sur « Modifier
              ».
            </p>
          ) : (
            <div className="choix-responsable">
              {responsable ? (
                <Photo
                  id={responsable.id}
                  prenom={responsable.prenom}
                  nom={responsable.nom}
                  version={photos?.get(responsable.id)?.photoVersion ?? null}
                  taille={48}
                />
              ) : (
                <span className="photo photo-initiales photo-vide" style={{ width: 48, height: 48 }} aria-hidden="true">
                  ?
                </span>
              )}
              <label>
                {titreResponsable(type)}
                <select
                  value={responsableId ?? ''}
                  onChange={(e) => setResponsableId(e.target.value ? Number(e.target.value) : null)}
                >
                  <option value="">Non désigné</option>
                  {existante.responsableId &&
                    agents &&
                    !agents.elements.some((a) => a.id === existante.responsableId) && (
                      <option value={existante.responsableId}>Responsable actuel (compte rattaché ailleurs)</option>
                    )}
                  {agents?.elements.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.prenom} {a.nom}
                      {a.fonction ? ` – ${a.fonction}` : ''}
                    </option>
                  ))}
                </select>
                <span className="aide">
                  {agents && agents.elements.length === 0
                    ? "Aucun compte actif n'est rattaché à cette entité."
                    : 'Parmi les comptes actifs rattachés à cette entité.'}
                </span>
              </label>
            </div>
          )}
          {existante && type === 'DIRECTION_GENERALE' && (
            <label>
              Directeur général adjoint
              <select value={adjointId ?? ''} onChange={(e) => setAdjointId(e.target.value ? Number(e.target.value) : null)}>
                <option value="">Non désigné</option>
                {existante.adjointId && agents && !agents.elements.some((a) => a.id === existante.adjointId) && (
                  <option value={existante.adjointId}>Adjoint actuel (compte rattaché ailleurs)</option>
                )}
                {agents?.elements.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.prenom} {a.nom}
                    {a.fonction ? ` – ${a.fonction}` : ''}
                  </option>
                ))}
              </select>
            </label>
          )}
        </fieldset>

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
            {enCours ? 'Enregistrement…' : existante ? 'Enregistrer' : 'Créer'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Retrait d'une entité à une date donnée ; les entités encore rattachées sont signalées. */
function RetraitEntite({
  direction,
  directions,
  onFermer,
  onEnregistre,
}: {
  direction: DirectionVue
  directions: DirectionVue[]
  onFermer: () => void
  onEnregistre: () => void
}) {
  const [dateFin, setDateFin] = useState(aujourdhuiIso)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)
  const rattachees = directions.filter((d) => d.actif && d.parentId === direction.id)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setEnCours(true)
    try {
      await api.post(`/api/directions/${direction.id}/retrait`, { dateFin, version: direction.version })
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
      setEnCours(false)
    }
  }

  return (
    <Dialogue titre={`Retirer « ${direction.libelle} »`} onFermer={onFermer} agrandissable={false}>
      <form onSubmit={soumettre}>
        <Intro icone="alerte" teinte="brique">
          L'entité reste dans l'historique avec sa date de fin. Les comptes qui y sont rattachés doivent d'abord être
          déplacés.
        </Intro>
        {rattachees.length > 0 && (
          <div className="alerte alerte-attention">
            Déplacez ou retirez d'abord {rattachees.length > 1 ? 'les entités rattachées' : "l'entité rattachée"} :
            <ul>
              {rattachees.map((r) => (
                <li key={r.id}>
                  {r.libelle} ({r.code})
                </li>
              ))}
            </ul>
          </div>
        )}
        <label>
          <span>
            Date de fin
            <Requis />
          </span>
          <input type="date" value={dateFin} onChange={(e) => setDateFin(e.target.value)} required />
        </label>
        {erreur && (
          <p className="alerte alerte-erreur" role="alert">
            {erreur}
          </p>
        )}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>
            Annuler
          </button>
          <button type="submit" className="danger" disabled={enCours || rattachees.length > 0}>
            {enCours ? 'Retrait…' : 'Retirer'}
          </button>
        </div>
      </form>
    </Dialogue>
  )
}
