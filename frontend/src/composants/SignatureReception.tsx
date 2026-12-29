import { useState, type ReactNode } from 'react'
import { api, ErreurApi } from '../api/client.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChampSignature from '../rh/ChampSignature.tsx'
import { Champ } from '../vehicules/Champs.tsx'
import ChoixPersonne from '../vehicules/ChoixPersonne.tsx'
import { agentDe, nomDe } from '../vehicules/personne.ts'
import CadreSignature from './CadreSignature.tsx'
import { ChampMotDePasse } from './ChampMotDePasse.tsx'
import ComparaisonSignature, { type AvisSignature, type ModeleSignature } from './ComparaisonSignature.tsx'
import Dialogue from './Dialogue.tsx'
import { useDonnees } from './outils.ts'
import type { Reception, RecuReception } from './receptions.ts'

const SANS_AVIS: AvisSignature = { comparaison: null, motif: '' }

interface Suite {
  reception: Reception
  /** Ce que la personne reçoit : elle le lit avant de signer. */
  contenu: ReactNode
  onFermer: () => void
  onFait: () => void
}

/**
 * État de la signature d'une remise, avec ce que l'agent peut faire. {@code remettre} : il gère cette remise et peut faire
 * signer la personne sur son écran. {@code ouvrir} : il vient de l'enregistrer, la fenêtre de signature s'ouvre tout de suite.
 */
export function EtatReception<T extends RecuReception>({
  reception: r,
  contenu,
  detailRecu,
  remettre = false,
  ouvrir = false,
  onFait,
}: {
  reception: Reception
  contenu: ReactNode
  detailRecu: (s: T) => ReactNode
  remettre?: boolean
  ouvrir?: boolean
  onFait: () => void
}) {
  const [fenetre, setFenetre] = useState<'signer' | 'confirmer' | 'voir' | null>(ouvrir && remettre && r.aSigner ? 'signer' : null)
  const suite = {
    reception: r,
    contenu,
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      onFait()
    },
  }
  return (
    <>
      {r.signee && (
        <button className="lien" onClick={() => setFenetre('voir')}>
          Voir la signature
        </button>
      )}
      {r.signatureAVerifier && <span className="pastille pastille-ambre">Signature à vérifier</span>}
      {r.aSigner && (
        <div>
          <span className="pastille pastille-ambre">À signer</span>
          {r.peutConfirmer && (
            <button className="lien" onClick={() => setFenetre('confirmer')}>
              Confirmer la réception
            </button>
          )}
          {remettre && (
            <button className="lien" onClick={() => setFenetre('signer')}>
              Faire signer
            </button>
          )}
        </div>
      )}
      {fenetre === 'signer' && <DialogueSignature {...suite} />}
      {fenetre === 'confirmer' && <DialogueConfirmer {...suite} />}
      {fenetre === 'voir' && <DialogueRecu url={r.url} detail={detailRecu} onFermer={suite.onFermer} />}
    </>
  )
}

/** Sur l'écran de celui qui remet : la personne signe dans le cadre, ou confirme avec son propre compte. */
export function DialogueSignature({ reception: r, contenu, onFermer, onFait }: Suite) {
  const [avecCompte, setAvecCompte] = useState(false)
  const [qui, setQui] = useState(r.destinataire)
  const [image, setImage] = useState<string | null>(null)
  const [identifiant, setIdentifiant] = useState('')
  const [motDePasse, setMotDePasse] = useState('')
  const [code, setCode] = useState('')
  const [codeRequis, setCodeRequis] = useState(false)
  const [avis, setAvis] = useState(SANS_AVIS)
  const agentId = agentDe(qui)
  // La signature du dossier RH, à comparer avec celle qui est tracée à l'écran.
  const { donnees: lu, erreur: erreurModele, recharger: relireModele } = useDonnees<ModeleSignature>(
    !avecCompte && agentId != null ? `${r.url}/signature/modele?agentId=${agentId}` : null,
  )
  // Pendant le chargement, le modèle d'une autre personne ne s'affiche pas.
  const modele = lu?.agentId === agentId ? lu : null
  // L'avis porte sur une seule personne.
  const changerQui = (p: typeof qui) => {
    setQui(p)
    setAvis(SANS_AVIS)
  }
  return (
    <FormulaireDialogue
      titre={`Signer la réception ${r.mots.de}`}
      icone={r.icone}
      teinte="ambre"
      intro={`À remplir par la personne qui reçoit ${r.mots.le}. Après la signature, la remise ne change plus.`}
      libelleEnvoi={avecCompte ? 'Confirmer la réception' : 'Signer'}
      onFermer={onFermer}
      envoyer={async () => {
        if (avecCompte) {
          try {
            await api.post(`${r.url}/signature/compte`, { identifiant, motDePasse, code: code || null, version: r.version })
          } catch (e) {
            // Compte avec double authentification : le code se demande une fois le mot de passe reconnu.
            if (e instanceof ErreurApi && e.code === 'CODE_REQUIS') setCodeRequis(true)
            throw e
          }
        } else {
          try {
            await api.post(`${r.url}/signature`, {
              image,
              agentId,
              nom: nomDe(qui),
              version: r.version,
              signatureRhId: modele?.signatureId ?? null,
              comparaison: avis.comparaison,
              motif: avis.comparaison === 'A_VERIFIER' ? avis.motif : null,
            })
          } catch (e) {
            // La RH a enregistré une nouvelle signature entre-temps : on la montre, à comparer de nouveau.
            if (e instanceof ErreurApi && e.code === 'COMPARAISON_OBLIGATOIRE') {
              setAvis(SANS_AVIS)
              relireModele()
            }
            throw e
          }
        }
        onFait()
      }}
    >
      <div className="recu-bons pleine-largeur">{contenu}</div>
      <fieldset className="choix-avis pleine-largeur">
        <legend>Comment signer ?</legend>
        <label className="case">
          <input type="radio" name="mode" checked={!avecCompte} onChange={() => setAvecCompte(false)} />
          Signer à l'écran
        </label>
        <label className="case">
          <input type="radio" name="mode" checked={avecCompte} onChange={() => setAvecCompte(true)} />
          Avec son compte SIGA
        </label>
      </fieldset>
      {avecCompte ? (
        <>
          {/* Le navigateur de celui qui remet ne doit ni proposer ses propres accès, ni garder ceux de l'autre. */}
          <Champ libelle="Identifiant de la personne qui reçoit" required autoComplete="off" valeur={identifiant} onChange={setIdentifiant} />
          <label>
            Son mot de passe
            <ChampMotDePasse required autoComplete="new-password" value={motDePasse} onChange={(e) => setMotDePasse(e.target.value)} />
          </label>
          {codeRequis && (
            <Champ libelle="Code à 6 chiffres de son application" required inputMode="numeric" autoComplete="off" maxLength={6} valeur={code} onChange={setCode} />
          )}
          <p className="aide pleine-largeur">Le mot de passe sert seulement à vérifier l'identité. Il n'est pas gardé et votre session reste ouverte.</p>
        </>
      ) : (
        <>
          <ChoixPersonne libelle={`Personne qui reçoit ${r.mots.le}`} url={r.urlAgents} requis valeur={qui} onChange={changerQui} />
          <CadreSignature onChange={setImage} />
          {erreurModele && <p className="alerte alerte-erreur pleine-largeur">{erreurModele}</p>}
          {modele && <ComparaisonSignature modele={modele} avis={avis} onChange={setAvis} />}
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Depuis sa propre session : la personne confirme avec son mot de passe ou son code. */
function DialogueConfirmer({ reception: r, contenu, onFermer, onFait }: Suite) {
  const [signature, setSignature] = useState('')
  return (
    <FormulaireDialogue
      titre={`Confirmer la réception ${r.mots.de}`}
      icone={r.icone}
      teinte="ambre"
      intro={`Vérifiez ${r.mots.le} avant de confirmer. Après, la remise ne change plus.`}
      libelleEnvoi="Confirmer la réception"
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`${r.url}/confirmation`, { signature, version: r.version })
        onFait()
      }}
    >
      <div className="recu-bons pleine-largeur">{contenu}</div>
      <ChampSignature valeur={signature} onChange={setSignature} document="le reçu" codeVerification={false} />
    </FormulaireDialogue>
  )
}

/** Reçu signé : qui a reçu quoi, de qui et quand. */
function DialogueRecu<T extends RecuReception>({ url, detail, onFermer }: { url: string; detail: (s: T) => ReactNode; onFermer: () => void }) {
  const { donnees: s, erreur } = useDonnees<T>(`${url}/signature`)
  return (
    <Dialogue titre="Réception signée" onFermer={onFermer}>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {s && <Recu recu={s} detail={detail(s)} />}
    </Dialogue>
  )
}

/** Le reçu lui-même, aussi montré en pleine page à ceux qui le vérifient. */
export function Recu({ recu: s, detail }: { recu: RecuReception; detail: ReactNode }) {
  return (
    <div className="recu-bons">
      {detail}
      <p>
        Reçu par <strong>{s.signataire}</strong>
        {s.exterieur && ' (sans dossier du personnel)'}
        <br />
        Remis par {s.remisPar}
        <br />
        Signé le {new Date(s.signeLe).toLocaleString('fr-FR', { dateStyle: 'long', timeStyle: 'short', timeZone: 'America/Port-au-Prince' })}
      </p>
      {s.image && <img src={s.image} alt={`Signature de ${s.signataire}`} />}
      {s.avecCompte && (
        <p className="alerte alerte-info">
          Réception confirmée avec son compte SIGA{s.image && ' : signature de son dossier apposée par SIGA'}.
        </p>
      )}
      {s.aVerifier && <p className="alerte alerte-attention">Signature à vérifier. Raison de la remise : {s.motifDoute}</p>}
      {s.signatureDossier && (
        <figure>
          <img src={s.signatureDossier} alt="Signature du dossier" />
          <figcaption className="discret">Signature du dossier, au moment de la remise</figcaption>
        </figure>
      )}
    </div>
  )
}
