import { useState } from 'react'
import { api } from '../api/client.ts'
import { Intro, Requis } from '../composants/Formulaire.tsx'
import { dateFr, dateHeureFr } from '../composants/outils.ts'
import { allegerImage } from '../composants/outilsPhoto.ts'
import { FormulaireRubrique } from './DialogueDossier.tsx'
import type { SignatairePapier, PapierSigne } from './decisionPapier.ts'

/**
 * Enregistre une décision signée sur papier par quelqu'un qui n'a aucun accès à SIGA : l'intérimaire extérieur du DG (Orelus,
 * 29 déc. 2026), ou le ministre pour un prêt du DG (30 déc.). Le document signé est obligatoire. `url` : adresse de la demande ; `onFait` reçoit la réponse du serveur.
 */
export function DialogueDecisionPapier<T = void>({
  signataire: i,
  url,
  objet,
  libelles = { accorder: 'Accordée', refuser: 'Refusée' },
  derogation,
  version,
  onFermer,
  onFait,
}: {
  signataire: SignatairePapier
  url: string
  /** Ce qui est décidé, en quelques mots. */
  objet: string
  libelles?: { accorder: string; refuser: string }
  /** Congé dont personne n'a encore contrôlé le solde ; `requise` : la demande le dépasse. */
  derogation?: { requise: boolean }
  version?: number | null
  onFermer: () => void
  onFait: (reponse: T) => void
}) {
  const [accorder, setAccorder] = useState<boolean | null>(null)
  const [nom, setNom] = useState('')
  const [signeeLe, setSigneeLe] = useState('')
  const [motif, setMotif] = useState('')
  const [motifDerogation, setMotifDerogation] = useState('')
  const [fichier, setFichier] = useState<File | null>(null)
  return (
    <FormulaireRubrique
      titre="Enregistrer une décision signée sur papier"
      libelle="Enregistrer la décision"
      demande={false}
      onFermer={onFermer}
      envoyer={async () => {
        const corps = new FormData()
        corps.append('accorder', String(accorder))
        corps.append('signeeLe', signeeLe)
        if (i.nom === null) corps.append('signataire', nom.trim())
        if (motif.trim()) corps.append('motif', motif.trim())
        if (accorder && motifDerogation.trim()) corps.append('derogation', motifDerogation.trim())
        if (version != null) corps.append('version', String(version))
        corps.append('fichier', await allegerImage(fichier!))
        onFait(await api.post<T>(`${url}/decision-papier`, corps))
      }}
    >
      <Intro icone="document" teinte="sarcelle" titre={objet}>
        Recopiez ce que {i.nom === null ? 'le ministre' : `${i.nom} (${i.fonction})`} a décidé et signé
        {i.nom !== null && ' à la place du DG'}, puis joignez le document. La décision portera son
        nom, et le vôtre comme personne qui l'a enregistrée.
      </Intro>
      <fieldset className="choix-avis pleine-largeur">
        <legend>
          Décision écrite sur le document <Requis />
        </legend>
        {([true, false] as const).map((oui) => (
          <label key={String(oui)} className="case">
            <input type="radio" name="decision" required checked={accorder === oui} onChange={() => setAccorder(oui)} />
            {oui ? libelles.accorder : libelles.refuser}
          </label>
        ))}
      </fieldset>
      {i.nom === null && (
        <label className="pleine-largeur">
          <span>
            Nom du ministre <Requis />
          </span>
          <input required maxLength={150} value={nom} onChange={(e) => setNom(e.target.value)} />
          <span className="aide">{i.fonction}. Écrivez son nom comme sur le document.</span>
        </label>
      )}
      <label>
        <span>
          Date de la signature <Requis />
        </span>
        <input type="date" required min={i.du} max={i.au} value={signeeLe} onChange={(e) => setSigneeLe(e.target.value)} />
        <span className="aide">
          Du {dateFr(i.du)} au {dateFr(i.au)}{i.nom === null ? ', depuis la demande.' : ', pendant son intérim.'}
        </span>
      </label>
      {accorder === false && (
        <label>
          <span>
            Motif <Requis />
          </span>
          <textarea required maxLength={500} rows={3} value={motif} onChange={(e) => setMotif(e.target.value)} />
        </label>
      )}
      {accorder && derogation && (
        <label>
          <span>Dérogation au solde {derogation.requise && <Requis />}</span>
          <input
            required={derogation.requise}
            maxLength={500}
            value={motifDerogation}
            onChange={(e) => setMotifDerogation(e.target.value)}
          />
          <span className="aide">
            {derogation.requise ? 'La demande dépasse le solde.' : 'Seulement si la demande dépasse le solde.'}
          </span>
        </label>
      )}
      <label className="pleine-largeur">
        <span>
          Document signé <Requis />
        </span>
        <input
          type="file"
          required
          accept="application/pdf,image/jpeg,image/png"
          onChange={(e) => setFichier(e.target.files?.[0] ?? null)}
        />
        <span className="aide">
          {i.nom === null && "Lettre du ministre, ou procès-verbal du Conseil d'administration. "}PDF, ou photo JPEG ou PNG, 10 Mo au plus.
        </span>
      </label>
    </FormulaireRubrique>
  )
}

/** Qui a signé, qui a enregistré, et le lien vers le document. */
export function DecisionSurPapier({ papier: p, url }: { papier: PapierSigne; url: string }) {
  return (
    <span>
      Signée sur papier par {p.signataire}, le {dateFr(p.signeeLe)}. Enregistrée par {p.enregistreePar}, le{' '}
      {dateHeureFr(p.enregistreeLe)}.{' '}
      <a href={`${url}/decision-papier`} target="_blank" rel="noreferrer">
        Voir le document signé
      </a>
    </span>
  )
}
