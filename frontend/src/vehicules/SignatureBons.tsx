import { useState } from 'react'
import { api, ErreurApi } from '../api/client.ts'
import { ChampMotDePasse } from '../composants/ChampMotDePasse.tsx'
import Dialogue from '../composants/Dialogue.tsx'
import { useDonnees } from '../composants/outils.ts'
import { FormulaireDialogue } from '../patrimoine/DialoguesBien.tsx'
import ChampSignature from '../rh/ChampSignature.tsx'
import CadreSignature from './CadreSignature.tsx'
import { Champ } from './Champs.tsx'
import ChoixPersonne from './ChoixPersonne.tsx'
import { detailBons, htg, montantBons } from './formats.ts'
import { agentDe, nomDe } from './personne.ts'
import type { RemiseASigner } from './remises.ts'
import { NumerosDeBons } from './StockBons.tsx'
import type { RecuSigne } from './types.ts'

interface Suite {
  remise: RemiseASigner
  onFermer: () => void
  onFait: () => void
}

/**
 * État de la signature d'une remise, avec ce que l'agent peut faire. {@code remettre} : il remet ces bons et peut faire
 * signer la personne sur son écran.
 */
export function EtatSignature({ remise: r, remettre = false, onFait }: { remise: RemiseASigner; remettre?: boolean; onFait: () => void }) {
  const [fenetre, setFenetre] = useState<'signer' | 'confirmer' | 'voir' | null>(null)
  const suite = {
    remise: r,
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
      {fenetre === 'voir' && <DialogueRecu remise={r} onFermer={suite.onFermer} />}
    </>
  )
}

/** Ce que la personne reçoit : elle le lit avant de signer. */
function BonsRecus({ remise: r }: { remise: RemiseASigner }) {
  return (
    <div className="recu-bons pleine-largeur">
      <strong>{htg(montantBons(r.coupures))}</strong> en bons de carburant
      <div>{detailBons(r.coupures)}</div>
      <NumerosDeBons plages={r.numeros} />
      <div className="discret">Pour : {r.pour}</div>
    </div>
  )
}

/** Sur l'écran de celui qui remet : la personne signe dans le cadre, ou confirme avec son propre compte. */
export function DialogueSignature({ remise: r, onFermer, onFait }: Suite) {
  const [avecCompte, setAvecCompte] = useState(false)
  const [qui, setQui] = useState(r.destinataire)
  const [image, setImage] = useState<string | null>(null)
  const [identifiant, setIdentifiant] = useState('')
  const [motDePasse, setMotDePasse] = useState('')
  const [code, setCode] = useState('')
  const [codeRequis, setCodeRequis] = useState(false)
  return (
    <FormulaireDialogue
      titre="Signer la réception des bons"
      icone="carburant"
      teinte="ambre"
      intro="À remplir par la personne qui reçoit les bons. Après la signature, la remise ne change plus."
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
          if (!image) throw new Error('La personne doit signer dans le cadre.')
          await api.post(`${r.url}/signature`, { image, agentId: agentDe(qui), nom: nomDe(qui), version: r.version })
        }
        onFait()
      }}
    >
      <BonsRecus remise={r} />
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
          <ChoixPersonne libelle="Personne qui reçoit les bons" requis valeur={qui} onChange={setQui} />
          <CadreSignature onChange={setImage} />
        </>
      )}
    </FormulaireDialogue>
  )
}

/** Depuis sa propre session : la personne confirme avec son mot de passe ou son code. */
function DialogueConfirmer({ remise: r, onFermer, onFait }: Suite) {
  const [signature, setSignature] = useState('')
  return (
    <FormulaireDialogue
      titre="Confirmer la réception des bons"
      icone="carburant"
      teinte="ambre"
      intro="Vérifiez les bons reçus avant de confirmer. Après, la remise ne change plus."
      libelleEnvoi="Confirmer la réception"
      onFermer={onFermer}
      envoyer={async () => {
        await api.post(`${r.url}/confirmation`, { signature, version: r.version })
        onFait()
      }}
    >
      <BonsRecus remise={r} />
      <ChampSignature valeur={signature} onChange={setSignature} document="le reçu" codeVerification={false} />
    </FormulaireDialogue>
  )
}

/** Reçu signé : qui a reçu quoi, de qui et quand. */
function DialogueRecu({ remise: r, onFermer }: { remise: RemiseASigner; onFermer: () => void }) {
  const { donnees: s, erreur } = useDonnees<RecuSigne>(`${r.url}/signature`)
  return (
    <Dialogue titre="Réception signée" onFermer={onFermer}>
      {erreur && <p className="alerte alerte-erreur">{erreur}</p>}
      {s && (
        <div className="recu-bons">
          <strong>{htg(s.montant)}</strong>
          <div>{s.bons}</div>
          <div className="discret">Pour : {s.beneficiaire}</div>
          <p>
            Reçu par <strong>{s.signataire}</strong>
            {s.exterieur && ' (sans dossier du personnel)'}
            <br />
            Remis par {s.remisPar}
            <br />
            Signé le {new Date(s.signeLe).toLocaleString('fr-FR', { dateStyle: 'long', timeStyle: 'short', timeZone: 'America/Port-au-Prince' })}
          </p>
          {s.image ? <img src={s.image} alt={`Signature de ${s.signataire}`} /> : <p className="alerte alerte-info">Réception confirmée avec son compte SIGA.</p>}
        </div>
      )}
    </Dialogue>
  )
}
