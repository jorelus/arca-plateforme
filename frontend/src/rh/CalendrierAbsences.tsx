import { useState } from 'react'
import { Link } from 'react-router-dom'
import { CarteFiche } from '../composants/Fiche.tsx'
import { dateFr, useDonnees } from '../composants/outils.ts'
import { correspond } from '../composants/recherche.ts'
import RechercheAgent from '../composants/RechercheAgent.tsx'
import ChoixEntite from './ChoixEntite.tsx'
import { moisCourant } from './outils.ts'
import type { Absence, Absences, EntiteVue } from './types.ts'

const JOURS = ['D', 'L', 'M', 'M', 'J', 'V', 'S']

/** Les jours d'une période, au format AAAA-MM-JJ (calcul en UTC : aucun décalage d'heure). */
function joursEntre(du: string, au: string): string[] {
  const jours: string[] = []
  for (let t = Date.parse(du); t <= Date.parse(au); t += 86_400_000) jours.push(new Date(t).toISOString().slice(0, 10))
  return jours
}

const couvre = (a: Absence, jour: string) => a.du <= jour && jour <= a.au

/** Nombre d'agents (et non de demandes) absents ce jour-là. */
const nombre = (absences: Absence[], jour: string, accordee: boolean) =>
  new Set(absences.filter((a) => a.accordee === accordee && couvre(a, jour)).map((a) => a.agentId)).size

/** Calendrier d'un mois : une ligne par agent absent, une colonne par jour, les absents comptés en bas. */
export default function CalendrierAbsences() {
  const [mois, setMois] = useState(moisCourant)
  const [entite, setEntite] = useState<number | null>(null)
  const [recherche, setRecherche] = useState('')
  const { donnees: entites } = useDonnees<EntiteVue[]>('/api/rh/entites')
  const { donnees: c, erreur } = useDonnees<Absences>(
    mois ? `/api/rh/conges/calendrier?mois=${mois}${entite ? `&directionId=${entite}` : ''}` : null,
  )

  const jours = c ? joursEntre(c.du, c.au) : []
  const chomes = new Set(c?.joursNonOuvrables)
  const lignes = new Map<number, Absence[]>()
  c?.absences
    .filter((a) => correspond(recherche, a.agent))
    .forEach((a) => lignes.set(a.agentId, [...(lignes.get(a.agentId) ?? []), a]))
  const libelleEntite = (id: number) => entites?.find((e) => e.id === id)?.libelle

  return (
    <>
      <div className="filtres">
        <label>
          Mois
          <input type="month" value={mois} onChange={(e) => setMois(e.target.value)} />
        </label>
        {entites && (
          <ChoixEntite
            libelle="Entité"
            entites={entites}
            valeur={entite}
            onChange={setEntite}
            videAutorise
            libelleVide="Toutes celles que je vois"
          />
        )}
        <RechercheAgent valeur={recherche} onChange={setRecherche} />
      </div>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {c && lignes.size === 0 && (
        <p className="discret">
          {recherche.trim() && c.absences.length > 0
            ? `Aucune absence pour « ${recherche.trim()} ».`
            : `Aucune absence ce mois-ci, sur ${c.effectif} agent${c.effectif > 1 ? 's' : ''}.`}
        </p>
      )}
      {c && lignes.size > 0 && (
        <>
          <p className="legende-absences">
            <span>
              <i className="absence-accordee" aria-hidden="true" /> Congé accordé
            </span>
            <span>
              <i className="absence-demandee" aria-hidden="true" /> Demande en cours
            </span>
            <span>
              <i className="absence-chome" aria-hidden="true" /> Week-end ou jour férié
            </span>
          </p>
          <div className="absences-defilement">
            <table className="tableau tableau-absences">
              <thead>
                <tr>
                  <th scope="col">Agent</th>
                  {jours.map((j) => (
                    <th key={j} scope="col" className={chomes.has(j) ? 'absence-chome' : undefined}>
                      <span aria-hidden="true">{JOURS[new Date(j).getUTCDay()]}</span>
                      {Number(j.slice(8))}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {[...lignes.entries()].map(([id, absences]) => (
                  <tr key={id}>
                    <th scope="row">
                      {absences[0].agent}
                      <span className="discret">{libelleEntite(absences[0].directionId)}</span>
                      {absences.map((a) => (
                        <Link key={a.demandeId} to={`/rh/conges/${a.demandeId}`}>
                          {a.type}, du {dateFr(a.du)} au {dateFr(a.au)}
                          {!a.accordee && ' (en cours)'}
                        </Link>
                      ))}
                    </th>
                    {jours.map((j) => {
                      const a = absences.find((x) => couvre(x, j))
                      return (
                        <td
                          key={j}
                          className={
                            chomes.has(j) ? 'absence-chome' : a ? (a.accordee ? 'absence-accordee' : 'absence-demandee') : undefined
                          }
                        />
                      )
                    })}
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <Total titre={`Absents sur ${c.effectif}`} jours={jours} chomes={chomes} absences={c.absences} accordee />
                <Total titre="Demandes en cours" jours={jours} chomes={chomes} absences={c.absences} accordee={false} />
              </tfoot>
            </table>
          </div>
        </>
      )}
    </>
  )
}

/** Ligne de total : agents absents chaque jour ouvrable, sans tenir compte de la recherche. */
function Total({
  titre,
  jours,
  chomes,
  absences,
  accordee,
}: {
  titre: string
  jours: string[]
  chomes: Set<string>
  absences: Absence[]
  accordee: boolean
}) {
  return (
    <tr>
      <th scope="row">{titre}</th>
      {jours.map((j) => (
        <td key={j} className={chomes.has(j) ? 'absence-chome' : undefined}>
          {!chomes.has(j) && (nombre(absences, j, accordee) || '')}
        </td>
      ))}
    </tr>
  )
}

/** Sur une demande à traiter : les collègues de la même entité absents pendant la période. */
export function AbsentsEnMemeTemps({ demandeId }: { demandeId: number }) {
  const { donnees: c } = useDonnees<Absences>(`/api/rh/conges/${demandeId}/absences`)
  if (!c) return null
  const accordees = new Set(c.absences.filter((a) => a.accordee).map((a) => a.agentId)).size
  return (
    <CarteFiche
      titre="Absents en même temps"
      icone="calendrier"
      teinte="ambre"
      sousTitre={`Dans la même entité, qui compte ${c.effectif} agent${c.effectif > 1 ? 's' : ''}`}
      libre
    >
      {c.absences.length === 0 ? (
        <p className="discret">Aucun autre congé accordé ou demandé sur cette période.</p>
      ) : (
        <>
          <p>
            <strong>{accordees}</strong> collègue{accordees > 1 ? 's' : ''} déjà en congé sur tout ou partie de la période.
          </p>
          <ul className="liste-absents">
            {c.absences.map((a) => (
              <li key={a.demandeId}>
                <strong>{a.agent}</strong> : {a.type}, du {dateFr(a.du)} au {dateFr(a.au)}
                {!a.accordee && ' (demande en cours)'}
              </li>
            ))}
          </ul>
        </>
      )}
    </CarteFiche>
  )
}
