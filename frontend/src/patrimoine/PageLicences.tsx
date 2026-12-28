import { useState } from 'react'
import { api } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { DialogueFactures, EtatFacture } from '../composants/Factures.tsx'
import { useEnvoiFactures } from '../composants/useEnvoiFactures.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from './DialoguesBien.tsx'
import { LIBELLES_TYPE_LICENCE, type AgentChoix, type Licence, type Logiciel, type TypeLicence } from './types.ts'

const vide = (v: string) => (v.trim() === '' ? null : v.trim())

/** Logiciels et licences (INF-04, RG-23) : postes attribués et libérés, échéances des abonnements. */
export default function PageLicences() {
  const { aPermission } = useAuth()
  const gerer = aPermission('PATRIMOINE_INFORMATIQUE_GERER')
  const [version, setVersion] = useState(0)
  const { donnees: licences, erreur } = useDonnees<Licence[]>(`/api/patrimoine/licences?v=${version}`)
  const { donnees: logiciels } = useDonnees<Logiciel[]>(`/api/patrimoine/logiciels?v=${version}`)
  const [fenetre, setFenetre] = useState<'logiciel' | 'licence' | null>(null)
  const [modifiee, setModifiee] = useState<Licence | null>(null)
  const [poste, setPoste] = useState<Licence | null>(null)
  const [factures, setFactures] = useState<Licence | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  const fait = () => {
    setFenetre(null)
    setModifiee(null)
    setPoste(null)
    setVersion((v) => v + 1)
  }
  const liberer = async (id: number) => {
    setErreurAction(null)
    try {
      await api.post(`/api/patrimoine/postes-licence/${id}/liberation`)
      fait()
    } catch (e) {
      setErreurAction(messageErreur(e))
    }
  }

  return (
    <section>
      <div className="titre-page">
        <h1>Logiciels et licences</h1>
        {gerer && (
          <div className="barre-actions">
            <button className="secondaire" onClick={() => setFenetre('logiciel')}>
              Nouveau logiciel
            </button>
            <button onClick={() => setFenetre('licence')}>Nouvelle licence</button>
          </div>
        )}
      </div>
      {(erreur || erreurAction) && <p className="alerte alerte-erreur">{erreur ?? erreurAction}</p>}
      {licences && licences.length === 0 && <p className="discret">Aucune licence.</p>}
      {licences?.map((l) => (
        <article key={l.id} className="fiche-licence">
          <h2>
            {l.logiciel} {l.reference && <span className="discret">({l.reference})</span>}{' '}
            {!l.active && <span className="pastille">Inactive</span>}
          </h2>
          <p>
            {LIBELLES_TYPE_LICENCE[l.type]} ; postes utilisés : <strong>{l.postesUtilises}</strong> sur {l.postes}
            {l.dateExpiration && ` ; expire le ${dateFr(l.dateExpiration)}`}
            {l.fournisseur && ` ; ${l.fournisseur}`}
          </p>
          <p>
            Facture : <EtatFacture nombre={l.factures} gerer={gerer} onOuvrir={() => setFactures(l)} />
          </p>
          {l.postesPris.length > 0 && (
            <table className="tableau">
              <thead>
                <tr>
                  <th>Poste ou agent</th>
                  <th>Depuis le</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {l.postesPris.map((p) => (
                  <tr key={p.id}>
                    <td>{p.titulaire}</td>
                    <td>{dateFr(p.dateDebut)}</td>
                    <td>
                      {gerer && (
                        <button className="lien" onClick={() => liberer(p.id)}>
                          Libérer
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          {gerer && (
            <div className="barre-actions">
              {l.active && l.postesUtilises < l.postes && (
                <button className="secondaire" onClick={() => setPoste(l)}>
                  Attribuer un poste
                </button>
              )}
              <button className="secondaire" onClick={() => setModifiee(l)}>
                Modifier
              </button>
            </div>
          )}
        </article>
      ))}
      {logiciels && logiciels.length > 0 && (
        <>
          <h2>Logiciels suivis</h2>
          <p>{logiciels.map((l) => l.nom + (l.editeur ? ` (${l.editeur})` : '')).join(', ')}</p>
        </>
      )}
      {fenetre === 'logiciel' && <DialogueLogiciel onFermer={() => setFenetre(null)} onFait={fait} />}
      {(fenetre === 'licence' || modifiee) && logiciels && (
        <DialogueLicence
          licence={modifiee}
          logiciels={logiciels}
          onFermer={() => {
            setFenetre(null)
            setModifiee(null)
          }}
          onFait={fait}
        />
      )}
      {factures && (
        <DialogueFactures
          titre={`Facture : licence ${factures.logiciel}`}
          url={`/api/patrimoine/licences/${factures.id}/factures`}
          gerer={gerer}
          onFermer={() => setFactures(null)}
          onChange={() => setVersion((v) => v + 1)}
        />
      )}
      {poste && <DialoguePoste licence={poste} onFermer={() => setPoste(null)} onFait={fait} />}
    </section>
  )
}

function DialogueLogiciel({ onFermer, onFait }: { onFermer: () => void; onFait: () => void }) {
  const [nom, setNom] = useState('')
  const [editeur, setEditeur] = useState('')
  return (
    <FormulaireDialogue
      titre="Nouveau logiciel"
      onFermer={onFermer}
      icone="ordinateur"
      teinte="sarcelle"
      intro="Ajoutez le logiciel au catalogue avant d'en enregistrer les licences."
      envoyer={async () => {
        await api.post('/api/patrimoine/logiciels', { nom: nom.trim(), editeur: vide(editeur), actif: true })
        onFait()
      }}
    >
      <label>
        Nom
        <input value={nom} required onChange={(e) => setNom(e.target.value)} />
      </label>
      <label>
        Éditeur
        <input value={editeur} onChange={(e) => setEditeur(e.target.value)} />
      </label>
    </FormulaireDialogue>
  )
}

function DialogueLicence({
  licence,
  logiciels,
  onFermer,
  onFait,
}: {
  licence: Licence | null
  logiciels: Logiciel[]
  onFermer: () => void
  onFait: () => void
}) {
  const [logicielId, setLogicielId] = useState<number | null>(licence?.logicielId ?? null)
  const [reference, setReference] = useState(licence?.reference ?? '')
  const [type, setType] = useState<TypeLicence>(licence?.type ?? 'ABONNEMENT')
  const [postes, setPostes] = useState(String(licence?.postes ?? 1))
  const [dateAchat, setDateAchat] = useState(licence?.dateAchat ?? '')
  const [dateExpiration, setDateExpiration] = useState(licence?.dateExpiration ?? '')
  const [fournisseur, setFournisseur] = useState(licence?.fournisseur ?? '')
  const [cout, setCout] = useState(licence?.cout == null ? '' : String(licence.cout))
  const [active, setActive] = useState(licence?.active ?? true)
  const facture = useEnvoiFactures<Licence>((l) => `/api/patrimoine/licences/${l.id}/factures`)
  return (
    <FormulaireDialogue
      titre={licence ? `Licence ${licence.logiciel}` : 'Nouvelle licence'}
      libelleEnvoi={facture.reste ? 'Envoyer la facture' : undefined}
      onFermer={facture.reste ? onFait : onFermer}
      icone="cle"
      teinte="violet"
      intro="Nombre de postes, échéance et coût : les échéances proches apparaissent dans la page des échéances."
      envoyer={async () => {
        const corps = {
          logicielId,
          reference: vide(reference),
          type,
          postes: Number(postes),
          dateAchat: vide(dateAchat),
          dateExpiration: vide(dateExpiration),
          fournisseur: vide(fournisseur),
          cout: vide(cout) === null ? null : Number(cout),
          active,
          version: licence?.version ?? null,
        }
        if (licence) await api.put(`/api/patrimoine/licences/${licence.id}`, corps)
        else await facture.envoyer(() => api.post<Licence>('/api/patrimoine/licences', corps))
        onFait()
      }}
    >
      {facture.reste ?? (
        <>
          <label>
            Logiciel
            <select
              value={logicielId ?? ''}
              required
              onChange={(e) => setLogicielId(e.target.value === '' ? null : Number(e.target.value))}
            >
              <option value="">— Choisir —</option>
              {logiciels.map((l) => (
                <option key={l.id} value={l.id}>
                  {l.nom}
                </option>
              ))}
            </select>
          </label>
          <label>
            Référence (clé, contrat)
            <input value={reference} onChange={(e) => setReference(e.target.value)} />
          </label>
          <div className="grille-2">
            <label>
              Type
              <select value={type} onChange={(e) => setType(e.target.value as TypeLicence)}>
                {(Object.keys(LIBELLES_TYPE_LICENCE) as TypeLicence[]).map((t) => (
                  <option key={t} value={t}>
                    {LIBELLES_TYPE_LICENCE[t]}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Nombre de postes
              <input type="number" min="1" value={postes} required onChange={(e) => setPostes(e.target.value)} />
            </label>
          </div>
          <div className="grille-2">
            <label>
              Date d'achat
              <input type="date" value={dateAchat} onChange={(e) => setDateAchat(e.target.value)} />
            </label>
            <label>
              Expiration
              <input
                type="date"
                value={dateExpiration}
                required={type === 'ABONNEMENT'}
                onChange={(e) => setDateExpiration(e.target.value)}
              />
            </label>
          </div>
          <div className="grille-2">
            <label>
              Fournisseur
              <input value={fournisseur} onChange={(e) => setFournisseur(e.target.value)} />
            </label>
            <label>
              Coût (HTG)
              <input type="number" min="0" step="0.01" value={cout} onChange={(e) => setCout(e.target.value)} />
            </label>
          </div>
          {licence && (
            <label className="case">
              <input type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} />
              Licence active
            </label>
          )}
          {!licence && facture.champ}
        </>
      )}
    </FormulaireDialogue>
  )
}

function DialoguePoste({ licence, onFermer, onFait }: { licence: Licence; onFermer: () => void; onFait: () => void }) {
  const [numero, setNumero] = useState('')
  const [recherche, setRecherche] = useState('')
  const [agentId, setAgentId] = useState<number | null>(null)
  const { donnees: agents } = useDonnees<AgentChoix[]>(`/api/patrimoine/agents?q=${encodeURIComponent(recherche.trim())}`)
  const { donnees: biens } = useDonnees<{ elements: { id: number; numeroInventaire: string; libelle: string }[] }>(
    numero.trim().length >= 2 ? `/api/patrimoine/biens?q=${encodeURIComponent(numero.trim())}&taille=10` : null,
  )
  const [bienId, setBienId] = useState<number | null>(null)
  return (
    <FormulaireDialogue
      titre={`Attribuer un poste de ${licence.logiciel}`}
      onFermer={onFermer}
      icone="ordinateur"
      teinte="bleu"
      intro="Un poste va à un ordinateur ou à un agent (licence nominative)."
      envoyer={async () => {
        await api.post(`/api/patrimoine/licences/${licence.id}/postes`, { bienId, agentId })
        onFait()
      }}
    >
      <label>
        Ordinateur (numéro d'inventaire)
        <input type="search" value={numero} onChange={(e) => setNumero(e.target.value)} />
      </label>
      {biens && (
        <label>
          Bien
          <select value={bienId ?? ''} onChange={(e) => setBienId(e.target.value === '' ? null : Number(e.target.value))}>
            <option value="">—</option>
            {biens.elements.map((b) => (
              <option key={b.id} value={b.id}>
                {b.numeroInventaire} – {b.libelle}
              </option>
            ))}
          </select>
        </label>
      )}
      <label>
        Ou un agent (nom ou matricule)
        <input type="search" value={recherche} onChange={(e) => setRecherche(e.target.value)} />
      </label>
      <label>
        Agent
        <select value={agentId ?? ''} onChange={(e) => setAgentId(e.target.value === '' ? null : Number(e.target.value))}>
          <option value="">—</option>
          {agents?.map((a) => (
            <option key={a.id} value={a.id}>
              {a.nomComplet} ({a.matricule})
            </option>
          ))}
        </select>
      </label>
    </FormulaireDialogue>
  )
}
