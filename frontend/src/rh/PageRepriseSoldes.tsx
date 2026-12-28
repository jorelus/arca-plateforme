import { useState, type FormEvent } from 'react'
import { api } from '../api/client.ts'
import { Intro } from '../composants/Formulaire.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import RechercheAgent from '../composants/RechercheAgent.tsx'
import { correspond } from '../composants/recherche.ts'
import { exerciceCourant } from './exercice.ts'
import { LIBELLES_STATUT_EMPLOI, type Solde, type StatutEmploi } from './types.ts'

/** Une ligne de la reprise : un agent et son solde de congé annuel ; `saisi` si la DRH l'a déjà repris. */
export interface LigneReprise {
  agentId: number
  matricule: string
  nomComplet: string
  statutEmploi: StatutEmploi
  dateEntree: string | null
  saisi: boolean
  solde: Solde
}

interface Saisie {
  joursAcquis: string
  joursReport: string
  joursPrisHorsSiga: string
}

const versSaisie = (l: LigneReprise): Saisie => ({
  joursAcquis: String(l.solde.acquis),
  joursReport: String(l.solde.report),
  joursPrisHorsSiga: String(l.solde.prisHorsSiga ?? 0),
})

/**
 * Reprise des soldes (Orelus, 21 déc. 2026) : la DRH reprend une seule fois le congé annuel des agents
 * déjà en poste avant SIGA (report de l'exercice passé, droit de l'exercice, jours déjà pris hors SIGA).
 */
export default function PageRepriseSoldes() {
  const [exercice, setExercice] = useState(exerciceCourant)
  const { donnees, erreur: erreurChargement, recharger } = useDonnees<LigneReprise[]>(
    `/api/rh/soldes/reprise?exercice=${exercice}`,
  )
  // Seules les lignes changées par la DRH ; les autres montrent le solde calculé.
  const [saisies, setSaisies] = useState<Record<number, Saisie>>({})
  const [erreur, setErreur] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  // La recherche réduit l'affichage seulement : les saisies des lignes cachées sont gardées et enregistrées.
  const [recherche, setRecherche] = useState('')
  const visibles = donnees?.filter((l) => correspond(recherche, l.nomComplet, l.matricule)) ?? []

  const valeur = (l: LigneReprise) => saisies[l.agentId] ?? versSaisie(l)

  const modifiees = (donnees ?? []).filter((l) => {
    const s = saisies[l.agentId]
    const o = versSaisie(l)
    return s !== undefined && (s.joursAcquis !== o.joursAcquis || s.joursReport !== o.joursReport || s.joursPrisHorsSiga !== o.joursPrisHorsSiga)
  })

  const changer = (l: LigneReprise, champ: keyof Saisie, v: string) =>
    setSaisies((avant) => ({ ...avant, [l.agentId]: { ...(avant[l.agentId] ?? versSaisie(l)), [champ]: v } }))

  // Envoie les seules lignes modifiées.
  const enregistrer = async (e: FormEvent) => {
    e.preventDefault()
    setErreur(null)
    setMessage(null)
    // Le navigateur ne contrôle pas une ligne cachée par la recherche : un champ vidé y deviendrait 0.
    const incomplete = modifiees.find((l) => Object.values(valeur(l)).some((v) => v === '' || Number(v) < 0))
    if (incomplete) {
      setRecherche('')
      setErreur(`Complétez les trois nombres de ${incomplete.nomComplet}.`)
      return
    }
    try {
      await api.put('/api/rh/soldes/reprise', {
        exercice,
        lignes: modifiees.map((l) => ({
          agentId: l.agentId,
          joursAcquis: Number(valeur(l).joursAcquis),
          joursReport: Number(valeur(l).joursReport),
          joursPrisHorsSiga: Number(valeur(l).joursPrisHorsSiga),
        })),
      })
      setMessage(`${modifiees.length} solde${modifiees.length > 1 ? 's' : ''} enregistré${modifiees.length > 1 ? 's' : ''}.`)
      setSaisies({})
      recharger()
    } catch (ex) {
      setErreur(messageErreur(ex))
    }
  }

  const restant = (l: LigneReprise) => {
    const s = valeur(l)
    const prisSiga = l.solde.pris - (l.solde.prisHorsSiga ?? 0)
    return Number(s.joursAcquis) + Number(s.joursReport) - Number(s.joursPrisHorsSiga) - prisSiga
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Reprise des soldes de congé</h1>
      </div>
      <Intro icone="plage" teinte="vert">
        À faire une seule fois, au démarrage de SIGA, pour les agents déjà en poste. Pour chacun : les jours non
        pris de l'exercice passé (report), le droit de l'exercice et les jours déjà pris hors SIGA depuis le début
        de l'exercice. Ensuite, SIGA déduit chaque congé et ajoute les nouveaux jours au 1er octobre.
      </Intro>
      <div className="filtres">
        <label>
          Exercice (année de début)
          <input
            type="number"
            value={exercice}
            onChange={(e) => {
              setSaisies({})
              setExercice(Number(e.target.value))
            }}
          />
        </label>
        <RechercheAgent valeur={recherche} onChange={setRecherche} />
      </div>
      {erreurChargement && <p className="alerte alerte-erreur">{erreurChargement}</p>}
      {donnees && (
        <form onSubmit={enregistrer}>
          <table className="tableau tableau-reprise">
            <thead>
              <tr>
                <th>Agent</th>
                <th>Statut</th>
                <th>Entrée</th>
                <th>Report</th>
                <th>Droit de l'exercice</th>
                <th>Pris hors SIGA</th>
                <th>Pris dans SIGA</th>
                <th>Restant</th>
                <th>Repris</th>
              </tr>
            </thead>
            <tbody>
              {visibles.map((l) => {
                const s = valeur(l)
                const r = restant(l)
                return (
                  <tr key={l.agentId}>
                    <td>
                      {l.nomComplet} <span className="discret">{l.matricule}</span>
                    </td>
                    <td>{LIBELLES_STATUT_EMPLOI[l.statutEmploi]}</td>
                    <td>{l.dateEntree ? dateFr(l.dateEntree) : '—'}</td>
                    {(['joursReport', 'joursAcquis', 'joursPrisHorsSiga'] as const).map((champ) => (
                      <td key={champ}>
                        <input
                          type="number"
                          min={0}
                          required
                          className="champ-court"
                          aria-label={`${champ === 'joursReport' ? 'Report' : champ === 'joursAcquis' ? 'Droit' : 'Pris hors SIGA'} de ${l.nomComplet}`}
                          value={s[champ]}
                          onChange={(e) => changer(l, champ, e.target.value)}
                        />
                      </td>
                    ))}
                    <td>{l.solde.pris - (l.solde.prisHorsSiga ?? 0)}</td>
                    <td className={r < 0 ? 'texte-erreur' : ''}>
                      <strong>{r}</strong>
                    </td>
                    <td>{l.saisi ? 'Oui' : 'Non'}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
          {donnees.length > 0 && visibles.length === 0 && <p className="discret">Aucun agent pour « {recherche.trim()} ».</p>}
          {erreur && (
            <p className="alerte alerte-erreur" role="alert">
              {erreur}
            </p>
          )}
          {message && (
            <p className="alerte alerte-succes" role="status">
              {message}
            </p>
          )}
          <div className="actions">
            <button type="submit" disabled={modifiees.length === 0}>
              Enregistrer {modifiees.length > 0 ? `(${modifiees.length})` : ''}
            </button>
          </div>
        </form>
      )}
    </section>
  )
}
