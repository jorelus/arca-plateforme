import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { ordonnerEnArbre } from '../composants/arbre.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import {
  accueilleDesComptes,
  estFixe,
  LIBELLES_DEPARTEMENT,
  LIBELLES_NOUVEAU,
  LIBELLES_TYPE,
  TYPES_ENFANTS,
  typesParents,
  type Departement,
  type DirectionVue,
  type PageVue,
  type TypeDirection,
  type UtilisateurVue,
} from './types.ts'

type Edition =
  | { mode: 'creation'; parent: DirectionVue; type: TypeDirection }
  | { mode: 'modification'; direction: DirectionVue }
  | { mode: 'retrait'; direction: DirectionVue }

/**
 * Organigramme de l'ARCA (SOC-06) : Conseil d'administration, à qui la DG rend compte (D-55) ;
 * Direction générale ; directions et unités (même rang, une unité
 * est dirigée par un coordonnateur) ; services ; sections.
 */
export default function PageOrganigramme() {
  const { aPermission } = useAuth()
  const peutGerer = aPermission('SOCLE_ORGANIGRAMME_GERER')
  const { donnees, erreur, recharger } = useDonnees<DirectionVue[]>('/api/directions')
  const [avecRetirees, setAvecRetirees] = useState(false)
  const [edition, setEdition] = useState<Edition | null>(null)

  const visibles = (donnees ?? []).filter((d) => avecRetirees || d.actif)
  const arbre = ordonnerEnArbre(visibles)

  return (
    <section>
      <div className="titre-page">
        <h1>Organigramme</h1>
        <label className="case">
          <input type="checkbox" checked={avecRetirees} onChange={(e) => setAvecRetirees(e.target.checked)} />
          Afficher les entités retirées
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <ul className="arbre">
        {arbre.map(({ direction: d, niveau }) => (
          <li key={d.id} style={{ paddingLeft: niveau * 28 }} className={d.actif ? '' : 'retiree'}>
            <span className={`pastille pastille-${d.type.toLowerCase()}`}>{LIBELLES_TYPE[d.type]}</span>
            <strong>{d.libelle}</strong> <span className="discret">{d.code}</span>
            {d.departement && (
              <span className="discret">
                {' '}
                · {LIBELLES_DEPARTEMENT[d.departement]}
                {d.localite && `, ${d.localite}`}
              </span>
            )}
            {!d.actif && <span className="discret"> · retirée le {dateFr(d.dateFin)}</span>}
            {peutGerer && d.actif && (
              <span className="actions-ligne">
                {TYPES_ENFANTS[d.type].map((t) => (
                  <button key={t} className="lien" onClick={() => setEdition({ mode: 'creation', parent: d, type: t })}>
                    Ajouter {LIBELLES_TYPE[t].toLowerCase()}
                  </button>
                ))}
                <button className="lien" onClick={() => setEdition({ mode: 'modification', direction: d })}>
                  Modifier
                </button>
                {!estFixe(d.type) && (
                  <button className="lien" onClick={() => setEdition({ mode: 'retrait', direction: d })}>
                    Retirer
                  </button>
                )}
              </span>
            )}
          </li>
        ))}
      </ul>
      {edition && donnees && (
        <EditionDirection
          edition={edition}
          directions={donnees}
          onFermer={() => setEdition(null)}
          onEnregistre={() => {
            setEdition(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}

/** Profondeur sous la DG : 1 direction ou unité, 2 service, 3 section. */
function niveau(type: TypeDirection): number {
  return type === 'SERVICE' ? 2 : type === 'SECTION' ? 3 : type === 'DIRECTION' || type === 'UNITE' || type === 'CELLULE' ? 1 : 0
}

function EditionDirection({
  edition,
  directions,
  onFermer,
  onEnregistre,
}: {
  edition: Edition
  directions: DirectionVue[]
  onFermer: () => void
  onEnregistre: () => void
}) {
  const existante = edition.mode === 'creation' ? null : edition.direction
  const [code, setCode] = useState(existante?.code ?? '')
  const [libelle, setLibelle] = useState(existante?.libelle ?? '')
  const [sigle, setSigle] = useState(existante?.sigle ?? '')
  const [parentId, setParentId] = useState<number | null>(
    edition.mode === 'creation' ? edition.parent.id : (existante?.parentId ?? null),
  )
  const [dateFin, setDateFin] = useState(aujourdhuiIso)
  const [erreur, setErreur] = useState<string | null>(null)

  const [type, setType] = useState<TypeDirection>(edition.mode === 'creation' ? edition.type : existante!.type)
  const [departement, setDepartement] = useState<Departement | null>(existante?.departement ?? null)
  const [localite, setLocalite] = useState(existante?.localite ?? '')
  const [responsableId, setResponsableId] = useState<number | null>(existante?.responsableId ?? null)
  const [adjointId, setAdjointId] = useState<number | null>(existante?.adjointId ?? null)
  // Le conseil et la DG ne se déplacent pas : pas de choix de rattachement.
  const niveauxParents = estFixe(type) ? [] : typesParents(type)
  const parentsPossibles = directions.filter(
    (d) => d.actif && niveauxParents.includes(d.type) && d.id !== existante?.id,
  )
  // Changement de niveau (service promu direction, direction devenue service…) : le code est
  // recalculé s'il est laissé vide, et les entités rattachées suivent.
  const changeDeNiveau = existante !== null && niveau(type) !== niveau(existante.type)
  const codeAutomatique = edition.mode === 'creation' || changeDeNiveau
  const changerType = (t: TypeDirection) => {
    setType(t)
    if (existante) setCode(niveau(t) !== niveau(existante.type) ? '' : existante.code)
    const valides = directions.filter((d) => d.actif && typesParents(t).includes(d.type) && d.id !== existante?.id)
    if (!valides.some((d) => d.id === parentId)) setParentId(valides[0]?.id ?? null)
  }
  // Le responsable se choisit parmi les comptes actifs rattachés à l'entité.
  const { donnees: agents } = useDonnees<PageVue<UtilisateurVue>>(
    edition.mode === 'modification' ? `/api/utilisateurs?directionId=${existante!.id}&statut=ACTIF&taille=100` : null,
  )

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      if (edition.mode === 'retrait') {
        await api.post(`/api/directions/${existante!.id}/retrait`, { dateFin, version: existante!.version })
      } else {
        const corps = { code, libelle, sigle, type, parentId, responsableId, adjointId, departement, localite, version: existante?.version }
        if (edition.mode === 'creation') await api.post('/api/directions', corps)
        else await api.put(`/api/directions/${existante!.id}`, corps)
      }
      onEnregistre()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  if (edition.mode === 'retrait') {
    return (
      <Dialogue titre={`Retirer « ${existante!.libelle} »`} onFermer={onFermer}>
        <form onSubmit={soumettre}>
          <p>
            L'entité reste dans l'historique avec sa date de fin. Les entités et les comptes qui y sont
            rattachés doivent d'abord être déplacés.
          </p>
          <label>
            Date de fin
            <input type="date" value={dateFin} onChange={(e) => setDateFin(e.target.value)} required />
          </label>
          {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
          <div className="actions">
            <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
            <button type="submit">Retirer</button>
          </div>
        </form>
      </Dialogue>
    )
  }

  return (
    <Dialogue
      titre={edition.mode === 'creation' ? LIBELLES_NOUVEAU[type] : `Modifier « ${existante!.libelle} »`}
      onFermer={onFermer}
    >
      <form onSubmit={soumettre}>
        <label>
          Code {codeAutomatique && '(facultatif)'}
          <input
            value={code}
            onChange={(e) => setCode(e.target.value.toUpperCase())}
            maxLength={20}
            placeholder={codeAutomatique ? (changeDeNiveau ? 'Recalculé automatiquement' : 'Automatique') : undefined}
            required={!codeAutomatique}
          />
          {codeAutomatique && (
            <span className="discret">
              Laissez vide : le code est formé à partir du sigle ou des initiales du libellé.
            </span>
          )}
        </label>
        <label>
          Libellé
          <input value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={150} required />
        </label>
        <label>
          Sigle (facultatif)
          <input value={sigle} onChange={(e) => setSigle(e.target.value)} maxLength={20} />
        </label>
        {edition.mode === 'modification' && !estFixe(existante!.type) && (
          <label>
            Niveau
            <select value={type} onChange={(e) => changerType(e.target.value as TypeDirection)}>
              <option value="DIRECTION">Direction (dirigée par un directeur)</option>
              <option value="UNITE">Unité (dirigée par un coordonnateur)</option>
              <option value="CELLULE">Cellule (dirigée par un responsable de cellule)</option>
              <option value="SERVICE">Service (dirigé par un chef de service)</option>
              <option value="SECTION">Section (dirigée par un chef de section)</option>
            </select>
            {changeDeNiveau && (
              <span className="discret">
                Les entités rattachées changent de niveau avec elle (les sections d'un service promu
                direction deviennent ses services). Agents, données et historique restent attachés.
              </span>
            )}
          </label>
        )}
        {niveauxParents.length > 0 && (
          <label>
            Rattachement
            <select value={parentId ?? ''} onChange={(e) => setParentId(Number(e.target.value))} required>
              {parentsPossibles.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.libelle} ({p.code})
                </option>
              ))}
            </select>
          </label>
        )}
        <label>
          Implantation
          <select
            value={departement ?? ''}
            onChange={(e) => setDepartement(e.target.value ? (e.target.value as Departement) : null)}
          >
            <option value="">Comme l'entité de rattachement</option>
            {(Object.keys(LIBELLES_DEPARTEMENT) as Departement[]).map((dep) => (
              <option key={dep} value={dep}>
                Département {LIBELLES_DEPARTEMENT[dep]}
              </option>
            ))}
          </select>
        </label>
        {departement && (
          <label>
            Ville ou commune (facultatif)
            <input value={localite} onChange={(e) => setLocalite(e.target.value)} maxLength={100} />
          </label>
        )}
        {edition.mode === 'modification' && !accueilleDesComptes(type) && (
          <p className="discret">Les membres du conseil n'ont pas de compte sur la plateforme.</p>
        )}
        {edition.mode === 'modification' && accueilleDesComptes(type) && (
          <label>
            {titreResponsable(type)}
            <select
              value={responsableId ?? ''}
              onChange={(e) => setResponsableId(e.target.value ? Number(e.target.value) : null)}
            >
              <option value="">Non désigné</option>
              {existante?.responsableId && !agents?.elements.some((a) => a.id === existante.responsableId) && (
                <option value={existante.responsableId}>Responsable actuel (compte rattaché ailleurs)</option>
              )}
              {agents?.elements.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.prenom} {a.nom}
                </option>
              ))}
            </select>
          </label>
        )}
        {edition.mode === 'modification' && type === 'DIRECTION_GENERALE' && (
          <label>
            Directeur général adjoint
            <select value={adjointId ?? ''} onChange={(e) => setAdjointId(e.target.value ? Number(e.target.value) : null)}>
              <option value="">Non désigné</option>
              {existante?.adjointId && !agents?.elements.some((a) => a.id === existante.adjointId) && (
                <option value={existante.adjointId}>Adjoint actuel (compte rattaché ailleurs)</option>
              )}
              {agents?.elements.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.prenom} {a.nom}
                </option>
              ))}
            </select>
          </label>
        )}
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}

/** Intitulé du responsable selon le niveau (le serveur renvoie le même dans titreResponsable). */
function titreResponsable(type: TypeDirection): string {
  return {
    CONSEIL_ADMINISTRATION: "Président du conseil d'administration",
    DIRECTION_GENERALE: 'Directeur général',
    DIRECTION: 'Directeur',
    UNITE: 'Coordonnateur',
    CELLULE: 'Responsable de cellule',
    SERVICE: 'Chef de service',
    SECTION: 'Chef de section',
  }[type]
}
