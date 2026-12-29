import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis, Section } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { ConfirmationRetrait, FormulaireRubrique } from '../rh/DialogueDossier.tsx'

export interface AutorisationDga {
  id: number
  pouvoir: string
  du: string
  /** Vide : jusqu'à ce que le DG la retire. */
  au: string | null
  limites: string
  enVigueur: boolean
  accordeePar: string
  accordeeLe: string
  retireePar: string | null
  retireeLe: string | null
}

export interface PouvoirDga {
  code: string
  nom: string
  /** Vide : le DG décide seul. */
  autorisation: AutorisationDga | null
}

export interface PouvoirsDga {
  dga: string[]
  peutAutoriser: boolean
  pouvoirs: PouvoirDga[]
  historique: AutorisationDga[]
}

const periode = (a: AutorisationDga) =>
  a.au ? `Du ${dateFr(a.du)} au ${dateFr(a.au)}` : `Depuis le ${dateFr(a.du)}, jusqu'à son retrait`

/** Pouvoirs du DGA : il ne décide que ce que le DG l'autorise à décider. Le DGA voit la même page, sans boutons. */
export default function PagePouvoirsDga() {
  const { donnees, erreur, recharger } = useDonnees<PouvoirsDga>('/api/pouvoirs-dga')
  /** Pouvoirs cochés à l'ouverture du formulaire ; vide : formulaire fermé. */
  const [saisie, setSaisie] = useState<string[] | null>(null)
  const [retrait, setRetrait] = useState<AutorisationDga | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const fait = (texte: string) => {
    setMessage(texte)
    setSaisie(null)
    setRetrait(null)
    recharger()
  }
  const libres = donnees?.pouvoirs.filter((p) => !p.autorisation) ?? []
  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Pouvoirs du DGA</h1>
          <p className="discret sous-titre">
            Sans autorisation du DG, le DGA ne décide rien. Le DG peut toujours décider lui-même et revenir sur une
            décision du DGA.
          </p>
        </div>
        {donnees?.peutAutoriser && libres.length > 0 && <button onClick={() => setSaisie([])}>Autoriser le DGA</button>}
      </div>
      {message && <p className="alerte alerte-succes">{message}</p>}
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
      {donnees && (
        <>
          <p>
            {donnees.dga.length > 0 ? (
              <>
                Directeur général adjoint : <strong>{donnees.dga.join(', ')}</strong>
              </>
            ) : (
              "Personne n'a le rôle de directeur général adjoint aujourd'hui. Une autorisation vaudra pour la personne qui le recevra."
            )}
          </p>
          <div className="tableau-large">
            <table className="tableau">
              <thead>
                <tr>
                  <th>Décision</th>
                  <th>Qui décide</th>
                  <th>Période</th>
                  <th>Limites fixées par le DG</th>
                  {donnees.peutAutoriser && <th aria-label="Actions" />}
                </tr>
              </thead>
              <tbody>
                {donnees.pouvoirs.map((p) => (
                  <tr key={p.code}>
                    <td>
                      <strong>{p.nom}</strong>
                    </td>
                    <td>
                      <Etat autorisation={p.autorisation} />
                    </td>
                    <td>{p.autorisation ? periode(p.autorisation) : '—'}</td>
                    <td>{p.autorisation?.limites ?? '—'}</td>
                    {donnees.peutAutoriser && (
                      <td>
                        {p.autorisation ? (
                          <button className="secondaire" aria-label={`Retirer : ${p.nom}`} onClick={() => setRetrait(p.autorisation)}>
                            Retirer
                          </button>
                        ) : (
                          <button className="secondaire" aria-label={`Autoriser : ${p.nom}`} onClick={() => setSaisie([p.code])}>
                            Autoriser
                          </button>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {donnees.historique.length > 0 && <Historique lignes={donnees.historique} />}
        </>
      )}
      {saisie && <Autorisation libres={libres} coches={saisie} onFermer={() => setSaisie(null)} onFait={fait} />}
      {retrait && (
        <ConfirmationRetrait
          titre="Retirer cette autorisation ?"
          objet={retrait.pouvoir}
          onFermer={() => setRetrait(null)}
          retirer={async () => {
            await api.supprimer(`/api/pouvoirs-dga/${retrait.id}`)
            fait(`${retrait.pouvoir} : le DG décide seul de nouveau.`)
          }}
        >
          Le DGA ne pourra plus décider, tout de suite. Ce qu'il a déjà décidé reste valable.
        </ConfirmationRetrait>
      )}
    </section>
  )
}

function Etat({ autorisation: a }: { autorisation: AutorisationDga | null }) {
  if (!a) return <span className="pastille">Le DG seul</span>
  return a.enVigueur ? (
    <span className="pastille pastille-valide">Le DG ou le DGA</span>
  ) : (
    <span className="pastille pastille-attente">Le DGA aussi, dès le {dateFr(a.du)}</span>
  )
}

/** Autorisations retirées ou arrivées à leur fin. */
function Historique({ lignes }: { lignes: AutorisationDga[] }) {
  return (
    <>
      <h2>Autorisations terminées</h2>
      <div className="tableau-large">
        <table className="tableau">
          <thead>
            <tr>
              <th>Décision</th>
              <th>Période prévue</th>
              <th>Donnée par</th>
              <th>Fin</th>
            </tr>
          </thead>
          <tbody>
            {lignes.map((a) => (
              <tr key={a.id}>
                <td>{a.pouvoir}</td>
                <td>{a.au ? `Du ${dateFr(a.du)} au ${dateFr(a.au)}` : `Dès le ${dateFr(a.du)}, sans date de fin`}</td>
                <td>{a.accordeePar}</td>
                <td>{a.retireeLe ? `Retirée par ${a.retireePar}, le ${dateHeureFr(a.retireeLe)}` : `Échue le ${dateFr(a.au)}`}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}

/** Le DG choisit les décisions, la période et les limites, que le décret oblige à écrire (art. 163.3). */
function Autorisation({
  libres,
  coches,
  onFermer,
  onFait,
}: {
  libres: PouvoirDga[]
  coches: string[]
  onFermer: () => void
  onFait: (texte: string) => void
}) {
  const [choix, setChoix] = useState(coches)
  const [du, setDu] = useState(aujourdhuiIso())
  const [au, setAu] = useState('')
  const [limites, setLimites] = useState('')
  const basculer = (code: string) => setChoix((c) => (c.includes(code) ? c.filter((x) => x !== code) : [...c, code]))
  return (
    <FormulaireRubrique
      titre="Autoriser le DGA à décider"
      libelle="Autoriser"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post('/api/pouvoirs-dga', { pouvoirs: choix, du, au: au || null, limites: limites.trim() })
        onFait('Autorisation enregistrée. Le DGA est prévenu.')
      }}
    >
      <Intro icone="bouclier" teinte="sarcelle" titre="Le DGA décidera en son nom, sous votre contrôle">
        Vous pourrez toujours décider vous-même, vous réserver une demande, revenir sur sa décision ou retirer
        l'autorisation.
      </Intro>
      <Section titre="Décisions autorisées" colonnes={false}>
        {libres.map((p) => (
          <label key={p.code} className="case">
            <input type="checkbox" checked={choix.includes(p.code)} onChange={() => basculer(p.code)} />
            <span>{p.nom}</span>
          </label>
        ))}
      </Section>
      <Section titre="Période">
        <label>
          <span>
            À partir du <Requis />
          </span>
          <input type="date" required min={aujourdhuiIso()} value={du} onChange={(e) => setDu(e.target.value)} />
        </label>
        <label>
          Jusqu'au (facultatif)
          <input type="date" min={du} value={au} onChange={(e) => setAu(e.target.value)} />
          <span className="aide">Sans date, l'autorisation dure jusqu'à ce que vous la retiriez.</span>
        </label>
      </Section>
      <label>
        <span>
          Limites <Requis />
        </span>
        <textarea required maxLength={500} rows={2} value={limites} onChange={(e) => setLimites(e.target.value)}
          placeholder="Par exemple : congés de dix jours au plus" />
        <span className="aide">
          Le décret du 17 mai 2005 demande de les écrire (art. 163.3) ; s'il n'y en a pas, écrivez « Aucune ». Le DGA les
          lit, mais SIGA ne les vérifie pas.
        </span>
      </label>
    </FormulaireRubrique>
  )
}
