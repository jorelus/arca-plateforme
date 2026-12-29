import { Fragment, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { correspond } from '../composants/recherche.ts'
import { Chiffre } from '../composants/TableauDeBord.tsx'
import ChoixEntite from './ChoixEntite.tsx'
import { ConfirmationRetrait, FormulaireRubrique } from './DialogueDossier.tsx'
import { LIBELLES_CATEGORIE, places, totaux, type LignePoste, type OccupantPoste, type TableauPostes } from './postes.ts'
import type { EntiteVue } from './types.ts'

/** Ce qu'il faut pour réenregistrer un poste tel qu'il est. */
const saisieDe = (l: LignePoste) => ({
  directionId: l.directionId,
  intitule: l.intitule,
  autresIntitules: l.autresIntitules,
  categorie: l.categorie,
  profil: l.profil,
  nombre: l.prevus,
  version: l.version,
})

/** Postes prévus, occupés et vacants, par direction et service ; la RH tient ici la liste des postes prévus. */
export default function TableauDesPostes({ onDemander }: { onDemander: (posteId: number) => void }) {
  const { aPermission } = useAuth()
  const gere = aPermission('RH_POSTE_GERER')
  const supprime = gere && aPermission('RH_DOSSIER_SUPPRIMER')
  const demande = aPermission('RH_POSTE_DEMANDER')
  const { donnees: t, erreur, recharger } = useDonnees<TableauPostes>('/api/rh/postes')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')
  const [entite, setEntite] = useState<number | null>(null)
  const [recherche, setRecherche] = useState('')
  const [vacantsSeuls, setVacantsSeuls] = useState(false)
  const [formulaire, setFormulaire] = useState<LignePoste | 'nouveau' | null>(null)
  const [aRattacher, setARattacher] = useState<LignePoste | null>(null)
  const [aRetirer, setARetirer] = useState<LignePoste | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [echec, setEchec] = useState<string | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!t) return <p>Chargement…</p>

  const fait = (texte: string) => {
    setFormulaire(null)
    setARattacher(null)
    setARetirer(null)
    setEchec(null)
    setMessage(texte)
    recharger()
  }
  const reprendre = async () => {
    try {
      const r = await api.post<{ ajoutes: number }>('/api/rh/postes/reprise', {})
      fait(`${r.ajoutes} poste${r.ajoutes > 1 ? 's ajoutés' : ' ajouté'} au tableau. Corrigez ensuite le nombre de places.`)
    } catch (ex) {
      setEchec(messageErreur(ex))
    }
  }

  // La direction choisie comprend ses services et ses sections.
  const dansEntite = (id: number): boolean => {
    if (entite === null || id === entite) return true
    const parent = entites?.find((e) => e.id === id)?.parentId
    return parent != null && dansEntite(parent)
  }
  const visibles = t.lignes.filter(
    (l) =>
      dansEntite(l.directionId) &&
      correspond(recherche, l.intitule, ...l.autresIntitules, ...l.occupants.map((o) => o.nom)) &&
      (!vacantsSeuls || l.vacants > 0 || l.bientotLibres > 0),
  )
  // Chaque direction est suivie de ses services : on trie par le chemin dans l'organigramme.
  const chemin = (id: number): string => {
    const e = entites?.find((x) => x.id === id)
    return e ? `${e.parentId ? chemin(e.parentId) : ''}/${e.libelle}` : ''
  }
  const groupes = new Map<string, LignePoste[]>()
  const triees = [...visibles].sort((a, b) => chemin(a.directionId).localeCompare(chemin(b.directionId), 'fr'))
  triees.forEach((l) => groupes.set(l.direction, [...(groupes.get(l.direction) ?? []), l]))
  const horsTableau = t.lignes.filter((l) => l.id === null)
  const total = totaux(visibles)

  return (
    <>
      <div className="tdb-chiffres">
        <Chiffre valeur={total.prevus} libelle="places prévues" />
        <Chiffre valeur={total.occupes} libelle="places occupées" />
        <Chiffre valeur={total.vacants} libelle="places vacantes" alerte />
        <Chiffre valeur={total.bientotLibres} libelle="places bientôt libres" />
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {echec && (
        <p className="alerte alerte-erreur" role="alert">
          {echec}
        </p>
      )}
      {gere && horsTableau.length > 0 && (
        <div className="alerte alerte-attention">
          <p>
            {horsTableau.length === 1
              ? "Un poste inscrit dans les dossiers n'est pas encore prévu."
              : `${horsTableau.length} postes inscrits dans les dossiers ne sont pas encore prévus.`}{' '}
            Rattachez-le{horsTableau.length > 1 && 's'} à un poste existant ou ajoutez-le{horsTableau.length > 1 && 's'} au
            tableau.
          </p>
          <button className="lien" onClick={reprendre}>
            Tout ajouter au tableau
          </button>
        </div>
      )}
      {t.sansPoste.length > 0 && (
        <p className="alerte alerte-info">
          Sans poste au dossier, donc absents de ce tableau :{' '}
          {t.sansPoste.map((a, i) => (
            <Fragment key={a.agentId}>
              {i > 0 && ', '}
              <Link to={`/rh/personnel/${a.agentId}`}>{a.nom}</Link>
            </Fragment>
          ))}
          .
        </p>
      )}
      <div className="filtres">
        {entites && (
          <ChoixEntite
            libelle="Direction ou service"
            entites={entites.filter((e) => t.lignes.some((l) => l.directionId === e.id || estSous(entites, l.directionId, e.id)))}
            valeur={entite}
            onChange={setEntite}
            videAutorise
            libelleVide="Toutes"
          />
        )}
        <label>
          Rechercher
          <input
            type="search"
            placeholder="Poste ou nom d'un agent"
            value={recherche}
            onChange={(e) => setRecherche(e.target.value)}
          />
        </label>
        <label className="case">
          <input type="checkbox" checked={vacantsSeuls} onChange={(e) => setVacantsSeuls(e.target.checked)} />
          Vacants ou bientôt libres seulement
        </label>
      </div>
      {gere && (
        <div className="actions actions-postes">
          <button onClick={() => setFormulaire('nouveau')}>Ajouter un poste prévu</button>
        </div>
      )}
      {visibles.length === 0 ? (
        <p className="discret">{t.lignes.length === 0 ? "Aucun poste prévu pour l'instant." : 'Aucun poste ne correspond.'}</p>
      ) : (
        <table className="tableau tableau-postes">
          <thead>
            <tr>
              <th>Poste</th>
              <th className="nombre">Prévues</th>
              <th className="nombre">Occupées</th>
              <th className="nombre">Vacantes</th>
              <th>Agents en poste</th>
              <th aria-label="Actions" />
            </tr>
          </thead>
          {[...groupes.entries()].map(([direction, lignes]) => {
            const s = totaux(lignes)
            return (
              <tbody key={direction}>
                <tr className="groupe-postes">
                  <th scope="rowgroup">{direction}</th>
                  <th className="nombre">{s.prevus}</th>
                  <th className="nombre">{s.occupes}</th>
                  <th className="nombre">{s.vacants}</th>
                  <th colSpan={2} />
                </tr>
                {lignes.map((l) => (
                  <tr key={l.id ?? l.intitule}>
                    <td>
                      <strong>{l.intitule}</strong> {l.categorie && <span className="pastille pastille-grise">Cat. {l.categorie}</span>}
                      {l.id === null && <span className="pastille pastille-ambre">Pas encore prévu</span>}
                      {l.autresIntitules.length > 0 && (
                        <div className="discret">Aussi écrit : {l.autresIntitules.join(', ')}</div>
                      )}
                      {l.demandes > 0 && (
                        <div>
                          <Link to="/rh/postes?vue=demandes">
                            {l.demandes} demande{l.demandes > 1 && 's'} en cours
                          </Link>
                        </div>
                      )}
                    </td>
                    <td className="nombre">{l.id === null ? '–' : l.prevus}</td>
                    <td className="nombre">{l.occupes}</td>
                    <td className="nombre">
                      {l.vacants > 0 ? <span className="pastille pastille-brique">{l.vacants}</span> : l.id === null ? '–' : 0}
                      {l.bientotLibres > 0 && <div className="discret">+ {l.bientotLibres} bientôt</div>}
                      {l.id !== null && l.occupes > l.prevus && <div className="discret">{l.occupes - l.prevus} de trop</div>}
                    </td>
                    <td>
                      <Occupants occupants={l.occupants} />
                    </td>
                    <td>
                      {demande && l.id !== null && l.vacants + l.bientotLibres > 0 && (
                        <button className="lien" onClick={() => onDemander(l.id!)}>
                          Demander de pourvoir
                        </button>
                      )}
                      {gere && (
                        <button className="lien" onClick={() => setFormulaire(l)}>
                          {l.id === null ? 'Ajouter au tableau' : 'Modifier'}
                        </button>
                      )}
                      {gere && l.id === null && t.lignes.some((x) => x.id !== null && x.directionId === l.directionId) && (
                        <button className="lien" onClick={() => setARattacher(l)}>
                          Rattacher
                        </button>
                      )}
                      {supprime && l.id !== null && (
                        <button className="lien" onClick={() => setARetirer(l)}>
                          Retirer
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            )
          })}
        </table>
      )}
      {formulaire && entites && (
        <FormulairePoste
          ligne={formulaire === 'nouveau' ? null : formulaire}
          entites={entites}
          onFermer={() => setFormulaire(null)}
          onFait={fait}
        />
      )}
      {aRattacher && (
        <Rattachement
          ligne={aRattacher}
          choix={t.lignes.filter((l) => l.id !== null && l.directionId === aRattacher.directionId)}
          onFermer={() => setARattacher(null)}
          onFait={fait}
        />
      )}
      {aRetirer && (
        <ConfirmationRetrait
          titre="Retirer ce poste du tableau ?"
          objet={`${aRetirer.intitule}, ${aRetirer.direction}`}
          onFermer={() => setARetirer(null)}
          retirer={async () => {
            await api.supprimer(`/api/rh/postes/${aRetirer.id}`)
            fait(`« ${aRetirer.intitule} » retiré du tableau.`)
          }}
        >
          Les dossiers des agents ne changent pas.
        </ConfirmationRetrait>
      )}
    </>
  )
}

/** Vrai si l'entité `id` se trouve sous l'entité `ancetre`. */
function estSous(entites: EntiteVue[], id: number, ancetre: number): boolean {
  const parent = entites.find((e) => e.id === id)?.parentId
  return parent != null && (parent === ancetre || estSous(entites, parent, ancetre))
}

/** Les agents en poste ; ceux dont le départ est annoncé portent la date quand on a le droit de la voir. */
function Occupants({ occupants }: { occupants: OccupantPoste[] }) {
  if (occupants.length === 0) return <span className="discret">Personne</span>
  return (
    <ul className="liste-occupants">
      {occupants.map((o, i) => (
        <li key={o.agentId ?? i}>
          {o.agentId ? <Link to={`/rh/personnel/${o.agentId}`}>{o.nom}</Link> : o.nom}
          {o.bientotLibre && (
            <span className="discret">
              {' '}
              – {o.raison === 'RETRAITE' ? 'retraite' : 'départ'} {o.libreLe ? `le ${dateFr(o.libreLe)}` : 'dans les prochains mois'}
            </span>
          )}
        </li>
      ))}
    </ul>
  )
}

/** Ajout ou correction d'un poste prévu (décret du 17 mai 2005, art. 88 : intitulé, entité, profil). */
function FormulairePoste({
  ligne,
  entites,
  onFermer,
  onFait,
}: {
  ligne: LignePoste | null
  entites: EntiteVue[]
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const existant = ligne !== null && ligne.id !== null
  const [directionId, setDirectionId] = useState<number | null>(ligne?.directionId ?? null)
  const [intitule, setIntitule] = useState(ligne?.intitule ?? '')
  const [nombre, setNombre] = useState(String(ligne ? (existant ? ligne.prevus : ligne.occupes) : 1))
  const [categorie, setCategorie] = useState(ligne?.categorie ?? '')
  const [profil, setProfil] = useState(ligne?.profil ?? '')
  const [autres, setAutres] = useState(ligne?.autresIntitules.join('\n') ?? '')
  return (
    <FormulaireRubrique
      titre={existant ? 'Modifier un poste prévu' : 'Ajouter un poste prévu'}
      libelle="Enregistrer"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          directionId,
          intitule: intitule.trim(),
          autresIntitules: autres.split('\n').map((x) => x.trim()).filter(Boolean),
          categorie: categorie || null,
          profil: profil.trim() || null,
          nombre: Number(nombre),
          version: ligne?.version ?? null,
        }
        if (existant) await api.put(`/api/rh/postes/${ligne.id}`, corps)
        else await api.post('/api/rh/postes', corps)
        onFait(`« ${corps.intitule} » enregistré : ${places(corps.nombre)}.`)
      }}
    >
      <Intro icone="mallette" titre={existant ? ligne.direction : 'Poste prévu'}>
        SIGA compte les places occupées d'après le poste et l'entité inscrits dans les dossiers.
      </Intro>
      {!existant && (
        <ChoixEntite libelle="Direction ou service" entites={entites} valeur={directionId} onChange={setDirectionId} />
      )}
      <label>
        <span>
          Intitulé du poste <Requis />
        </span>
        <input required maxLength={150} value={intitule} onChange={(e) => setIntitule(e.target.value)} />
      </label>
      <label>
        <span>
          Nombre de places prévues <Requis />
        </span>
        <input type="number" required min={0} max={999} value={nombre} onChange={(e) => setNombre(e.target.value)} />
      </label>
      <label>
        Catégorie d'emploi (décret de 2005)
        <select value={categorie} onChange={(e) => setCategorie(e.target.value)}>
          <option value="">Non précisée</option>
          {Object.entries(LIBELLES_CATEGORIE).map(([c, libelle]) => (
            <option key={c} value={c}>
              {libelle}
            </option>
          ))}
        </select>
      </label>
      <label>
        Profil demandé
        <textarea maxLength={1000} rows={3} value={profil} onChange={(e) => setProfil(e.target.value)} />
      </label>
      <label>
        Autres façons d'écrire ce poste dans les dossiers, une par ligne
        <textarea rows={2} placeholder="Directrice" value={autres} onChange={(e) => setAutres(e.target.value)} />
      </label>
    </FormulaireRubrique>
  )
}

/** Un même poste écrit autrement : ses agents comptent alors avec le poste prévu choisi. */
function Rattachement({
  ligne,
  choix,
  onFermer,
  onFait,
}: {
  ligne: LignePoste
  choix: LignePoste[]
  onFermer: () => void
  onFait: (message: string) => void
}) {
  const [cible, setCible] = useState('')
  return (
    <FormulaireRubrique
      titre="Rattacher à un poste prévu"
      libelle="Rattacher"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        const l = choix.find((c) => String(c.id) === cible)!
        await api.put(`/api/rh/postes/${l.id}`, { ...saisieDe(l), autresIntitules: [...l.autresIntitules, ligne.intitule] })
        onFait(`« ${ligne.intitule} » compte maintenant avec « ${l.intitule} ».`)
      }}
    >
      <Intro icone="mallette" teinte="ambre" titre={ligne.intitule}>
        Si ce poste est le même qu'un poste prévu, écrit autrement, ses agents seront comptés avec lui. Leurs dossiers ne
        changent pas.
      </Intro>
      <label>
        <span>
          Poste prévu <Requis />
        </span>
        <select required value={cible} onChange={(e) => setCible(e.target.value)}>
          <option value="">— Choisir —</option>
          {choix.map((c) => (
            <option key={c.id} value={c.id!}>
              {c.intitule}
            </option>
          ))}
        </select>
      </label>
    </FormulaireRubrique>
  )
}
