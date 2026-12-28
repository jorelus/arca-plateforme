import { useState } from 'react'
import { api } from '../api/client.ts'
import { aujourdhuiIso, dateFr, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import { useAccesVehicules } from './acces.ts'
import { Champ, Texte } from './Champs.tsx'
import ChoixAgent from './ChoixAgent.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { texte } from './formats.ts'
import { PastillePermis } from './Pastilles.tsx'
import type { Permis, PermisDuParc } from './types.ts'

type Fenetre = { nom: 'permis'; permis?: Permis; agent?: PermisDuParc['manquants'][number] } | { nom: 'suppression'; permis: Permis }

function DialoguePermis({
  permis: p,
  agent,
  enregistres,
  onFermer,
  onFait,
}: {
  permis?: Permis
  agent?: PermisDuParc['manquants'][number]
  /** Un agent n'a qu'un permis : ceux déjà enregistrés se modifient. */
  enregistres: Permis[]
  onFermer: () => void
  onFait: () => void
}) {
  const [agentId, setAgentId] = useState<number | null>(p?.agentId ?? agent?.agentId ?? null)
  const [numero, setNumero] = useState(p?.numero ?? '')
  const [categorie, setCategorie] = useState(p?.categorie ?? '')
  const [dateDelivrance, setDateDelivrance] = useState(p?.dateDelivrance ?? '')
  const [dateExpiration, setDateExpiration] = useState(p?.dateExpiration ?? '')
  const [observations, setObservations] = useState(p?.observations ?? '')
  const nom = p?.agent ?? agent?.agent
  return (
    <FormulaireDialogue
      titre={nom ? `Permis de ${nom}` : 'Enregistrer un permis'}
      icone="badge"
      teinte="bleu"
      intro="La logistique et le chauffeur sont prévenus avant l'expiration, puis si le permis est expiré."
      onFermer={onFermer}
      envoyer={async () => {
        const corps = {
          agentId,
          numero,
          categorie: texte(categorie),
          dateDelivrance: texte(dateDelivrance),
          dateExpiration,
          observations: texte(observations),
          version: p?.version,
        }
        await (p ? api.put(`/api/vehicules/permis/${p.id}`, corps) : api.post('/api/vehicules/permis', corps))
        onFait()
      }}
    >
      {!nom && (
        <ChoixAgent
          libelle="Chauffeur"
          valeur={agentId}
          onChange={setAgentId}
          requis
          empechement={(id) => (enregistres.some((e) => e.agentId === id) ? 'Permis déjà enregistré' : undefined)}
        />
      )}
      <Champ libelle="Numéro du permis" required maxLength={50} valeur={numero} onChange={setNumero} />
      <Champ libelle="Catégorie" maxLength={50} valeur={categorie} onChange={setCategorie} />
      <Champ libelle="Délivré le" type="date" max={aujourdhuiIso()} valeur={dateDelivrance} onChange={setDateDelivrance} />
      <Champ libelle="Expire le" type="date" required min={dateDelivrance || undefined} valeur={dateExpiration} onChange={setDateExpiration} />
      <Texte libelle="Observations" valeur={observations} onChange={setObservations} />
    </FormulaireDialogue>
  )
}

const simple = (v: string) => v.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

/** Permis de conduire de ceux qui conduisent, les plus urgents d'abord. */
export default function PagePermis() {
  const { gerer } = useAccesVehicules()
  const { donnees, erreur, recharger } = useDonnees<PermisDuParc>('/api/vehicules/permis')
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [recherche, setRecherche] = useState('')
  const mots = simple(recherche).split(/\s+/).filter(Boolean)
  const trouve = (...textes: string[]) => mots.every((m) => simple(textes.join(' ')).includes(m))
  const permis = donnees?.permis.filter((p) => trouve(p.agent, p.numero)) ?? []
  const manquants = donnees?.manquants.filter((a) => trouve(a.agent)) ?? []
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      recharger()
    },
  }
  return (
    <section>
      <div className="titre-page">
        <h1>Permis des chauffeurs</h1>
        {gerer && <button onClick={() => setFenetre({ nom: 'permis' })}>Enregistrer un permis</button>}
      </div>
      <p className="aide">La logistique et le chauffeur sont prévenus avant l'expiration, avec le même délai que les papiers des véhicules.</p>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {donnees && donnees.permis.length + donnees.manquants.length > 0 && (
        <div className="filtres">
          <label>
            Rechercher un agent
            <input type="search" placeholder="Nom ou numéro du permis" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
          </label>
        </div>
      )}
      {mots.length > 0 && permis.length + manquants.length === 0 && <p className="alerte alerte-info">Aucun permis enregistré pour « {recherche.trim()} ».</p>}
      {manquants.length > 0 && (
        <>
          <h2>Permis à enregistrer</h2>
          <p className="aide">Ces agents conduisent une mission ou ont un véhicule.</p>
          <ul className="tdb-liste">
            {manquants.map((a) => (
              <li key={a.agentId}>
                {a.agent}{' '}
                {gerer && (
                  <button className="lien" onClick={() => setFenetre({ nom: 'permis', agent: a })}>
                    Enregistrer son permis
                  </button>
                )}
              </li>
            ))}
          </ul>
        </>
      )}
      {donnees?.permis.length === 0 && (
        <div className="etat-vide">
          <strong>Aucun permis enregistré.</strong>
        </div>
      )}
      {permis.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Chauffeur</th>
              <th>Numéro</th>
              <th>Catégorie</th>
              <th>Délivré le</th>
              <th>Expire le</th>
              <th>État</th>
              {gerer && <th />}
            </tr>
          </thead>
          <tbody>
            {permis.map((p) => (
              <tr key={p.id}>
                <td>
                  {p.agent}
                  {p.observations && <div className="discret">{p.observations}</div>}
                </td>
                <td>{p.numero}</td>
                <td>{p.categorie}</td>
                <td>{dateFr(p.dateDelivrance)}</td>
                <td>{dateFr(p.dateExpiration)}</td>
                <td>
                  <PastillePermis etat={p.etat} />
                </td>
                {gerer && (
                  <td>
                    <button className="lien" onClick={() => setFenetre({ nom: 'permis', permis: p })}>
                      Modifier
                    </button>
                    <button className="lien" onClick={() => setFenetre({ nom: 'suppression', permis: p })}>
                      Supprimer
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {fenetre?.nom === 'permis' && <DialoguePermis permis={fenetre.permis} agent={fenetre.agent} enregistres={donnees?.permis ?? []} {...suite} />}
      {fenetre?.nom === 'suppression' && (
        <DialogueConfirmation
          titre="Confirmer la suppression"
          message={`Supprimer définitivement le permis de ${fenetre.permis.agent} ?`}
          bouton="Supprimer"
          url={`/api/vehicules/permis/${fenetre.permis.id}`}
          suppression
          {...suite}
        />
      )}
    </section>
  )
}
