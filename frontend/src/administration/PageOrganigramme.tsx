import { useMemo, useRef, useState, type CSSProperties } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { ordonnerEnArbre } from '../composants/arbre.ts'
import Photo from '../composants/Photo.tsx'
import { Chiffre } from '../composants/TableauDeBord.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import type { EntiteVue, ResponsableVue } from '../organigramme/PageOrganigrammeArca.tsx'
import { chemin, titreResponsable } from './codeEntite.ts'
import FormulaireEntite, { type Edition } from './FormulaireEntite.tsx'
import {
  accueilleDesComptes,
  estFixe,
  LIBELLES_DEPARTEMENT,
  LIBELLES_TYPE,
  TYPES_ENFANTS,
  type DirectionVue,
  type TypeDirection,
} from './types.ts'

/** Texte sans accents ni majuscules, pour la recherche. */
const sansAccents = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

/**
 * Organigramme de l'ARCA (SOC-06) : Conseil d'administration, à qui la DG rend compte (D-55) ;
 * Direction générale ; directions et unités (même rang, une unité est dirigée par un
 * coordonnateur) ; services ; sections. À gauche l'arbre (repliable, avec recherche), à droite
 * la fiche de l'entité choisie et ses actions.
 */
export default function PageOrganigramme() {
  const { aPermission } = useAuth()
  const peutGerer = aPermission('SOCLE_ORGANIGRAMME_GERER')
  const { donnees, erreur, recharger } = useDonnees<DirectionVue[]>('/api/directions')
  // Noms et photos des responsables (page ouverte à tous les agents) ; facultatif.
  const { donnees: organigramme, recharger: rechargerOrganigramme } = useDonnees<EntiteVue[]>('/api/organigramme')
  const [avecRetirees, setAvecRetirees] = useState(false)
  const [recherche, setRecherche] = useState('')
  const [replies, setReplies] = useState<Set<number>>(new Set())
  const [choisieId, setChoisieId] = useState<number | null>(null)
  const [edition, setEdition] = useState<Edition | null>(null)
  const refFiche = useRef<HTMLDivElement>(null)
  // Sur téléphone et tablette, la fiche passe sous l'arbre : on la fait venir à l'écran.
  const choisir = (id: number) => {
    setChoisieId(id)
    if (window.matchMedia?.('(max-width: 1100px)').matches) {
      requestAnimationFrame(() => refFiche.current?.scrollIntoView?.({ behavior: 'smooth', block: 'start' }))
    }
  }

  const toutes = useMemo(() => donnees ?? [], [donnees])
  const parId = useMemo(() => new Map(toutes.map((d) => [d.id, d])), [toutes])
  const responsables = useMemo(() => {
    const m = new Map<number, ResponsableVue>()
    for (const e of organigramme ?? []) if (e.responsable) m.set(e.responsable.id, e.responsable)
    return m
  }, [organigramme])
  const responsableDe = (d: DirectionVue) =>
    d.responsableId === null ? null : (responsables.get(d.responsableId) ?? null)

  const visibles = toutes.filter((d) => avecRetirees || d.actif)
  const arbre = ordonnerEnArbre(visibles)
  const enfants = (id: number) => visibles.filter((d) => d.parentId === id)

  // Recherche : les entités trouvées, avec leurs entités de rattachement pour garder le contexte.
  const terme = sansAccents(recherche.trim())
  const trouvees = new Set<number>()
  const affichees = new Set<number>()
  if (terme) {
    for (const d of visibles) {
      const r = responsableDe(d)
      const texte = sansAccents([d.libelle, d.code, d.sigle, r && `${r.prenom} ${r.nom}`].filter(Boolean).join(' '))
      if (texte.includes(terme)) {
        trouvees.add(d.id)
        chemin(d, parId).forEach((x) => affichees.add(x.id))
      }
    }
  }
  const estMasquee = (d: DirectionVue) => {
    if (terme) return !affichees.has(d.id)
    for (let p = d.parentId; p !== null; p = parId.get(p)?.parentId ?? null) if (replies.has(p)) return true
    return false
  }
  const lignes = arbre.filter(({ direction }) => !estMasquee(direction))

  // Replie ou déplie une branche de l'arbre.
  const basculer = (id: number) =>
    setReplies((r) => {
      const n = new Set(r)
      if (n.has(id)) n.delete(id)
      else n.add(id)
      return n
    })
  const avecEnfants = visibles.filter((d) => enfants(d.id).length > 0).map((d) => d.id)
  const toutReplie = avecEnfants.length > 0 && avecEnfants.every((id) => replies.has(id))

  const actives = toutes.filter((d) => d.actif)
  // Nombre d'entités actives des niveaux donnés.
  const compter = (...types: TypeDirection[]) => actives.filter((d) => types.includes(d.type)).length
  const sansResponsable = actives.filter((d) => accueilleDesComptes(d.type) && d.responsableId === null).length

  const choisie =
    (choisieId !== null ? parId.get(choisieId) : undefined) ??
    toutes.find((d) => d.type === 'DIRECTION_GENERALE') ??
    null

  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Organigramme</h1>
          <p className="discret sous-titre">
            Structure de l'ARCA : directions, unités, services et sections, avec leurs responsables.
          </p>
        </div>
        <Link className="bouton bouton-secondaire" to="/organigramme">
          Voir le schéma
        </Link>
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {!donnees && !erreur && <p className="chargement">Chargement…</p>}

      {donnees && (
        <>
          <div className="tdb-chiffres">
            <Chiffre valeur={compter('DIRECTION')} libelle="Directions" />
            <Chiffre valeur={compter('UNITE')} libelle="Unités" />
            <Chiffre valeur={compter('CELLULE')} libelle="Cellules" />
            <Chiffre valeur={compter('SERVICE')} libelle="Services" />
            <Chiffre valeur={compter('SECTION')} libelle="Sections" />
            <Chiffre valeur={sansResponsable} libelle="Sans responsable désigné" alerte />
          </div>

          <div className="oa-outils">
            <label className="oa-recherche">
              <span className="visuellement-cache">Rechercher une entité</span>
              <input
                type="search"
                value={recherche}
                onChange={(e) => setRecherche(e.target.value)}
                placeholder="Rechercher par libellé, sigle, code ou responsable…"
              />
            </label>
            <label className="case">
              <input type="checkbox" checked={avecRetirees} onChange={(e) => setAvecRetirees(e.target.checked)} />
              Afficher les entités retirées
            </label>
            {!terme && (
              <button
                type="button"
                className="lien"
                onClick={() => setReplies(toutReplie ? new Set() : new Set(avecEnfants))}
              >
                {toutReplie ? 'Tout déplier' : 'Tout replier'}
              </button>
            )}
          </div>

          <div className="oa-disposition">
            <div className="oa-panneau">
              {terme && (
                <p className="discret oa-resultat">
                  {trouvees.size === 0
                    ? 'Aucune entité ne correspond.'
                    : `${trouvees.size} entité${trouvees.size > 1 ? 's' : ''} trouvée${trouvees.size > 1 ? 's' : ''}`}
                </p>
              )}
              <ul className="oa-arbre" aria-label="Entités de l'organigramme">
                {lignes.map(({ direction: d, niveau }) => {
                  const nbEnfants = enfants(d.id).length
                  const ouverte = terme ? true : !replies.has(d.id)
                  const r = responsableDe(d)
                  const classes = [
                    'oa-ligne',
                    `oa-${d.type.toLowerCase()}`,
                    d.actif ? '' : 'retiree',
                    choisie?.id === d.id ? 'oa-choisie' : '',
                    terme && !trouvees.has(d.id) ? 'oa-contexte' : '',
                  ]
                  return (
                    <li
                      key={d.id}
                      className={classes.filter(Boolean).join(' ')}
                      style={{ '--niveau': niveau } as CSSProperties}
                    >
                      {nbEnfants > 0 ? (
                        <button
                          type="button"
                          className="oa-bascule"
                          aria-expanded={ouverte}
                          aria-label={`${ouverte ? 'Replier' : 'Déplier'} ${d.libelle}`}
                          onClick={() => basculer(d.id)}
                          disabled={!!terme}
                        >
                          {ouverte ? '▾' : '▸'}
                        </button>
                      ) : (
                        <span className="oa-bascule" aria-hidden="true" />
                      )}
                      <button
                        type="button"
                        className="oa-entite"
                        aria-current={choisie?.id === d.id ? 'true' : undefined}
                        onClick={() => choisir(d.id)}
                      >
                        <span className={`pastille pastille-${d.type.toLowerCase()}`}>{LIBELLES_TYPE[d.type]}</span>
                        <span className="oa-libelle">
                          {d.libelle}
                          {d.sigle && d.sigle !== d.libelle && <span className="discret"> ({d.sigle})</span>}
                        </span>
                        <code className="code-entite">{d.code}</code>
                        {!d.actif && <span className="discret"> · retirée le {dateFr(d.dateFin)}</span>}
                        <span className="oa-responsable">
                          {r ? (
                            <>
                              <Photo id={r.id} prenom={r.prenom} nom={r.nom} version={r.photoVersion} taille={24} />
                              <span>
                                {r.prenom} {r.nom}
                              </span>
                            </>
                          ) : d.responsableId !== null ? (
                            <span className="discret">Responsable désigné</span>
                          ) : accueilleDesComptes(d.type) && d.actif ? (
                            <span className="oa-sans-responsable">À désigner</span>
                          ) : null}
                        </span>
                        {nbEnfants > 0 && !ouverte && <span className="oa-compte">{nbEnfants}</span>}
                      </button>
                    </li>
                  )
                })}
              </ul>
            </div>

            <div ref={refFiche} className="oa-fiche-ancre">
              {choisie && (
                <FicheEntite
                  entite={choisie}
                  parId={parId}
                  rattachees={toutes.filter((d) => d.parentId === choisie.id && (avecRetirees || d.actif))}
                  responsable={responsableDe(choisie)}
                  peutGerer={peutGerer}
                  onChoisir={choisir}
                  onEditer={setEdition}
                />
              )}
            </div>
          </div>
        </>
      )}

      {edition && donnees && (
        <FormulaireEntite
          edition={edition}
          directions={donnees}
          photos={responsables}
          onFermer={() => setEdition(null)}
          onEnregistre={() => {
            setEdition(null)
            recharger()
            rechargerOrganigramme()
          }}
        />
      )}
    </section>
  )
}

/** Fiche de lecture d'une entité : responsable, rattachement, implantation, entités rattachées, actions. */
function FicheEntite({
  entite: d,
  parId,
  rattachees,
  responsable: r,
  peutGerer,
  onChoisir,
  onEditer,
}: {
  entite: DirectionVue
  parId: Map<number, DirectionVue>
  rattachees: DirectionVue[]
  responsable: ResponsableVue | null
  peutGerer: boolean
  onChoisir: (id: number) => void
  onEditer: (e: Edition) => void
}) {
  const parent = d.parentId === null ? null : (parId.get(d.parentId) ?? null)
  // Implantation héritée : la première entité de rattachement qui en a une.
  let implantation: DirectionVue | null = null
  for (
    let x: DirectionVue | null = d;
    x && !implantation;
    x = x.parentId === null ? null : (parId.get(x.parentId) ?? null)
  ) {
    if (x.departement) implantation = x
  }
  const titre = d.titreResponsable || titreResponsable(d.type)

  return (
    <aside className={`oa-fiche oa-fiche-${d.type.toLowerCase()}`} aria-label={`Fiche : ${d.libelle}`}>
      <div className="oa-fiche-entete">
        <span className={`pastille pastille-${d.type.toLowerCase()}`}>{LIBELLES_TYPE[d.type]}</span>
        {!d.actif && <span className="pastille pastille-retiree">Retirée le {dateFr(d.dateFin)}</span>}
        <h2>{d.libelle}</h2>
        <nav className="fil-entite" aria-label="Rattachement">
          {chemin(d, parId)
            .slice(0, -1)
            .map((x) => (
              <button key={x.id} type="button" className="lien" onClick={() => onChoisir(x.id)}>
                {x.sigle || x.code}
              </button>
            ))}
          <strong>{d.sigle || d.code}</strong>
        </nav>
      </div>

      {accueilleDesComptes(d.type) ? (
        <div className="oa-responsable-fiche">
          {r ? (
            <Photo id={r.id} prenom={r.prenom} nom={r.nom} version={r.photoVersion} taille={64} />
          ) : (
            <span className="photo photo-initiales photo-vide" style={{ width: 64, height: 64 }} aria-hidden="true">
              ?
            </span>
          )}
          <div>
            <div className="discret">{titre}</div>
            {r ? (
              <>
                <strong>
                  {r.prenom} {r.nom}
                </strong>
                {r.fonction && <div className="discret">{r.fonction}</div>}
              </>
            ) : d.responsableId !== null ? (
              <strong>Désigné</strong>
            ) : (
              <span className="oa-sans-responsable">Non désigné</span>
            )}
          </div>
        </div>
      ) : (
        <p className="aide">
          Les membres du conseil n'ont pas de compte sur la plateforme. La Direction générale lui rend compte.
        </p>
      )}

      <dl className="oa-details">
        <dt>Code</dt>
        <dd>
          <code className="code-entite">{d.code}</code>
        </dd>
        <dt>Sigle</dt>
        <dd>{d.sigle || <span className="discret">—</span>}</dd>
        <dt>Rattachée à</dt>
        <dd>
          {parent ? (
            <button type="button" className="lien" onClick={() => onChoisir(parent.id)}>
              {parent.libelle}
            </button>
          ) : (
            <span className="discret">Sommet de l'organigramme</span>
          )}
        </dd>
        <dt>Implantation</dt>
        <dd>
          {implantation?.departement ? (
            <>
              {LIBELLES_DEPARTEMENT[implantation.departement]}
              {implantation.localite && `, ${implantation.localite}`}
              {implantation.id !== d.id && (
                <span className="discret"> (comme {implantation.sigle || implantation.code})</span>
              )}
            </>
          ) : (
            'Siège'
          )}
        </dd>
        <dt>En place depuis</dt>
        <dd>{dateFr(d.dateDebut)}</dd>
      </dl>

      <h3>
        Entités rattachées <span className="discret">({rattachees.length})</span>
      </h3>
      {rattachees.length === 0 ? (
        <p className="discret">Aucune.</p>
      ) : (
        <ul className="oa-rattachees">
          {[...rattachees]
            .sort((a, b) => a.libelle.localeCompare(b.libelle, 'fr'))
            .map((x) => (
              <li key={x.id} className={x.actif ? '' : 'retiree'}>
                <span className={`pastille pastille-${x.type.toLowerCase()}`}>{LIBELLES_TYPE[x.type]}</span>
                <button type="button" className="lien" onClick={() => onChoisir(x.id)}>
                  {x.libelle}
                </button>
              </li>
            ))}
        </ul>
      )}

      {peutGerer && d.actif && (
        <div className="oa-actions">
          <button type="button" onClick={() => onEditer({ mode: 'modification', direction: d })}>
            Modifier
          </button>
          {TYPES_ENFANTS[d.type].map((t) => (
            <button
              key={t}
              type="button"
              className="secondaire"
              onClick={() => onEditer({ mode: 'creation', parent: d, type: t })}
            >
              Ajouter {LIBELLES_TYPE[t].toLowerCase()}
            </button>
          ))}
          {!estFixe(d.type) && (
            <button
              type="button"
              className="secondaire bouton-danger"
              onClick={() => onEditer({ mode: 'retrait', direction: d })}
            >
              Retirer
            </button>
          )}
        </div>
      )}
    </aside>
  )
}
