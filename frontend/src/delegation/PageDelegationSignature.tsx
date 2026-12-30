import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis, Section } from '../composants/Formulaire.tsx'
import { aujourdhuiIso, dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { ConfirmationRetrait, FormulaireRubrique } from '../rh/DialogueDossier.tsx'

export interface DelegationSignature {
  id: number
  objet: string
  beneficiaire: string
  du: string
  au: string
  absence: string
  publication: string
  precisions: string | null
  enVigueur: boolean
  accordeePar: string
  accordeeLe: string
  retireePar: string | null
  retireeLe: string | null
}

/** Affaire courante que le DG peut faire signer ; `delegation` vide : il signe seul. */
export interface ObjetDelegable {
  code: string
  nom: string
  delegation: DelegationSignature | null
}

export interface VueDelegations {
  dga: { id: number; nom: string }[]
  peutDeleguer: boolean
  objets: ObjetDelegable[]
  historique: DelegationSignature[]
}

const periode = (d: DelegationSignature) => `Du ${dateFr(d.du)} au ${dateFr(d.au)}`

/** Le DG fait signer des affaires courantes au DGA pendant une absence. Le DGA voit la même page, sans boutons. */
export default function PageDelegationSignature() {
  const { donnees, erreur, recharger } = useDonnees<VueDelegations>('/api/delegation-signature')
  /** Affaires cochées à l'ouverture du formulaire ; vide : formulaire fermé. */
  const [saisie, setSaisie] = useState<string[] | null>(null)
  const [retrait, setRetrait] = useState<DelegationSignature | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const fait = (texte: string) => {
    setMessage(texte)
    setSaisie(null)
    setRetrait(null)
    recharger()
  }
  const libres = donnees?.objets.filter((o) => !o.delegation) ?? []
  const peutDeleguer = donnees?.peutDeleguer && donnees.dga.length > 0
  return (
    <section>
      <div className="titre-page">
        <div>
          <h1>Délégation de signature</h1>
          <p className="discret sous-titre">
            Le DGA ne décide rien en son nom. Pendant une absence du DG, il peut signer à sa place les affaires courantes
            ci-dessous (décret du 17 mai 2005, art. 167 à 170). Le DG peut toujours signer lui-même.
          </p>
        </div>
        {peutDeleguer && libres.length > 0 && (
          <button onClick={() => setSaisie(libres.map((o) => o.code))}>Déléguer ma signature</button>
        )}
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
                Directeur général adjoint : <strong>{donnees.dga.map((p) => p.nom).join(', ')}</strong>
              </>
            ) : (
              "Personne n'a le rôle de directeur général adjoint aujourd'hui : la signature ne peut pas être déléguée."
            )}
          </p>
          <div className="tableau-large">
            <table className="tableau">
              <thead>
                <tr>
                  <th>Affaire</th>
                  <th>Qui signe</th>
                  <th>Période</th>
                  <th>Absence et publication</th>
                  {donnees.peutDeleguer && <th aria-label="Actions" />}
                </tr>
              </thead>
              <tbody>
                {donnees.objets.map((o) => (
                  <tr key={o.code}>
                    <td>
                      <strong>{o.nom}</strong>
                    </td>
                    <td>
                      <Etat delegation={o.delegation} />
                    </td>
                    <td>{o.delegation ? periode(o.delegation) : '—'}</td>
                    <td>
                      {o.delegation ? (
                        <>
                          {o.delegation.absence}
                          <div className="discret">{o.delegation.publication}</div>
                          {o.delegation.precisions && <div>Précisions : {o.delegation.precisions}</div>}
                        </>
                      ) : (
                        '—'
                      )}
                    </td>
                    {donnees.peutDeleguer && (
                      <td>
                        {o.delegation ? (
                          <button className="secondaire" aria-label={`Retirer : ${o.nom}`} onClick={() => setRetrait(o.delegation)}>
                            Retirer
                          </button>
                        ) : (
                          peutDeleguer && (
                            <button className="secondaire" aria-label={`Déléguer : ${o.nom}`} onClick={() => setSaisie([o.code])}>
                              Déléguer
                            </button>
                          )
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
      {donnees && saisie && (
        <Delegation dga={donnees.dga} libres={libres} coches={saisie} onFermer={() => setSaisie(null)} onFait={fait} />
      )}
      {retrait && (
        <ConfirmationRetrait
          titre="Retirer cette délégation ?"
          objet={retrait.objet}
          onFermer={() => setRetrait(null)}
          retirer={async () => {
            await api.supprimer(`/api/delegation-signature/${retrait.id}`)
            fait(`${retrait.objet} : le DG signe seul de nouveau.`)
          }}
        >
          Le DGA ne pourra plus signer, tout de suite. Ce qu'il a déjà signé reste valable. Le retrait se publie aussi au
          Journal officiel (art. 169.2).
        </ConfirmationRetrait>
      )}
    </section>
  )
}

function Etat({ delegation: d }: { delegation: DelegationSignature | null }) {
  if (!d) return <span className="pastille">Le DG seul</span>
  return d.enVigueur ? (
    <span className="pastille pastille-valide">Le DG, ou {d.beneficiaire} pour lui</span>
  ) : (
    <span className="pastille pastille-attente">
      {d.beneficiaire} aussi, dès le {dateFr(d.du)}
    </span>
  )
}

/** Délégations retirées ou arrivées à leur fin. */
function Historique({ lignes }: { lignes: DelegationSignature[] }) {
  return (
    <>
      <h2>Délégations terminées</h2>
      <div className="tableau-large">
        <table className="tableau">
          <thead>
            <tr>
              <th>Affaire</th>
              <th>À qui</th>
              <th>Période prévue</th>
              <th>Donnée par</th>
              <th>Publication</th>
              <th>Fin</th>
            </tr>
          </thead>
          <tbody>
            {lignes.map((d) => (
              <tr key={d.id}>
                <td>{d.objet}</td>
                <td>{d.beneficiaire}</td>
                <td>{periode(d)}</td>
                <td>{d.accordeePar}</td>
                <td>{d.publication}</td>
                <td>{d.retireeLe ? `Retirée par ${d.retireePar}, le ${dateHeureFr(d.retireeLe)}` : `Échue le ${dateFr(d.au)}`}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}

/** Le DG écrit l'objet, la durée, l'absence et la publication, que le décret exige (art. 167 et 169). */
function Delegation({
  dga,
  libres,
  coches,
  onFermer,
  onFait,
}: {
  dga: VueDelegations['dga']
  libres: ObjetDelegable[]
  coches: string[]
  onFermer: () => void
  onFait: (texte: string) => void
}) {
  const [beneficiaireId, setBeneficiaireId] = useState(dga[0].id)
  const [choix, setChoix] = useState(coches)
  const [du, setDu] = useState(aujourdhuiIso())
  const [au, setAu] = useState('')
  const [absence, setAbsence] = useState('')
  const [publication, setPublication] = useState('')
  const [precisions, setPrecisions] = useState('')
  const basculer = (code: string) => setChoix((c) => (c.includes(code) ? c.filter((x) => x !== code) : [...c, code]))
  return (
    <FormulaireRubrique
      titre="Déléguer ma signature"
      libelle="Déléguer"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        await api.post('/api/delegation-signature', {
          beneficiaireId,
          objets: choix,
          du,
          au,
          absence: absence.trim(),
          publication: publication.trim(),
          precisions: precisions.trim() || null,
        })
        onFait('Délégation enregistrée. Le DGA est prévenu.')
      }}
    >
      <Intro
        icone="bouclier"
        teinte="sarcelle"
        titre={dga.length === 1 ? `${dga[0].nom} signera à votre place et en votre nom` : 'Le DGA signera à votre place et en votre nom'}
      >
        Vous pourrez toujours signer vous-même, vous réserver une demande, revenir sur ce qu'il a signé ou retirer la
        délégation.
      </Intro>
      {dga.length > 1 && (
        <label>
          <span>
            À qui <Requis />
          </span>
          <select value={beneficiaireId} onChange={(e) => setBeneficiaireId(Number(e.target.value))}>
            {dga.map((p) => (
              <option key={p.id} value={p.id}>
                {p.nom}
              </option>
            ))}
          </select>
        </label>
      )}
      <Section titre="Affaires courantes" colonnes={false}>
        {libres.map((o) => (
          <label key={o.code} className="case">
            <input type="checkbox" checked={choix.includes(o.code)} onChange={() => basculer(o.code)} />
            <span>{o.nom}</span>
          </label>
        ))}
      </Section>
      <Section titre="Votre absence">
        <label>
          <span>
            Du <Requis />
          </span>
          <input type="date" required min={aujourdhuiIso()} value={du} onChange={(e) => setDu(e.target.value)} />
        </label>
        <label>
          <span>
            Au (inclus) <Requis />
          </span>
          <input type="date" required min={du} value={au} onChange={(e) => setAu(e.target.value)} />
        </label>
        <label className="pleine-largeur">
          <span>
            Raison <Requis />
          </span>
          <input required maxLength={200} value={absence} onChange={(e) => setAbsence(e.target.value)}
            placeholder="Par exemple : congé, mission à l'étranger" />
        </label>
      </Section>
      <label>
        <span>
          Publication au Journal officiel <Requis />
        </span>
        <input required maxLength={200} value={publication} onChange={(e) => setPublication(e.target.value)}
          placeholder="Numéro et date du Moniteur" />
        <span className="aide">La délégation et son retrait doivent y être publiés (art. 169.2).</span>
      </label>
      <label>
        Précisions (facultatif)
        <textarea maxLength={500} rows={2} value={precisions} onChange={(e) => setPrecisions(e.target.value)} />
        <span className="aide">Le DGA les lit, mais SIGA ne les vérifie pas.</span>
      </label>
    </FormulaireRubrique>
  )
}
