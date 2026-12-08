import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { ordonnerEnArbre } from '../composants/arbre.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { aujourdhuiIso, dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { LIBELLES_TYPE, TYPE_ENFANT, type DirectionVue, type TypeDirection } from './types.ts'

type Edition =
  | { mode: 'creation'; parent: DirectionVue; type: TypeDirection }
  | { mode: 'modification'; direction: DirectionVue }
  | { mode: 'retrait'; direction: DirectionVue }

/** Organigramme de l'ARCA (SOC-06) : directions, services et unités. */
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
          Afficher les unités retirées
        </label>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      <ul className="arbre">
        {arbre.map(({ direction: d, niveau }) => (
          <li key={d.id} style={{ paddingLeft: niveau * 28 }} className={d.actif ? '' : 'retiree'}>
            <span className={`pastille pastille-${d.type.toLowerCase()}`}>{LIBELLES_TYPE[d.type]}</span>
            <strong>{d.libelle}</strong> <span className="discret">{d.code}</span>
            {!d.actif && <span className="discret"> · retirée le {dateFr(d.dateFin)}</span>}
            {peutGerer && d.actif && (
              <span className="actions-ligne">
                {TYPE_ENFANT[d.type] && (
                  <button
                    className="lien"
                    onClick={() => setEdition({ mode: 'creation', parent: d, type: TYPE_ENFANT[d.type]! })}
                  >
                    Ajouter {LIBELLES_TYPE[TYPE_ENFANT[d.type]!].toLowerCase()}
                  </button>
                )}
                <button className="lien" onClick={() => setEdition({ mode: 'modification', direction: d })}>
                  Modifier
                </button>
                {d.type !== 'DIRECTION_GENERALE' && (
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

  const type = edition.mode === 'creation' ? edition.type : existante!.type
  const typeParent: TypeDirection | null =
    type === 'DIRECTION' ? 'DIRECTION_GENERALE' : type === 'SERVICE' ? 'DIRECTION' : type === 'UNITE' ? 'SERVICE' : null
  const parentsPossibles = directions.filter((d) => d.actif && d.type === typeParent)

  const soumettre = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    try {
      if (edition.mode === 'retrait') {
        await api.post(`/api/directions/${existante!.id}/retrait`, { dateFin, version: existante!.version })
      } else {
        const corps = { code, libelle, sigle, type, parentId, version: existante?.version }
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
            L'unité reste dans l'historique avec sa date de fin. Ses sous-unités et les comptes qui y sont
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
      titre={edition.mode === 'creation' ? `Nouvelle ${LIBELLES_TYPE[type].toLowerCase()}` : `Modifier « ${existante!.libelle} »`}
      onFermer={onFermer}
    >
      <form onSubmit={soumettre}>
        <label>
          Code
          <input value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} maxLength={20} required />
        </label>
        <label>
          Libellé
          <input value={libelle} onChange={(e) => setLibelle(e.target.value)} maxLength={150} required />
        </label>
        <label>
          Sigle (facultatif)
          <input value={sigle} onChange={(e) => setSigle(e.target.value)} maxLength={20} />
        </label>
        {typeParent && (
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
        {erreur && <p className="alerte alerte-erreur" role="alert">{erreur}</p>}
        <div className="actions">
          <button type="button" className="secondaire" onClick={onFermer}>Annuler</button>
          <button type="submit">Enregistrer</button>
        </div>
      </form>
    </Dialogue>
  )
}
