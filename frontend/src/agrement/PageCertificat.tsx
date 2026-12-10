import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { DialogueMotif } from './PageCompagnie.tsx'
import { PastilleCertificat } from './Pastille.tsx'
import { ouvrirPdf } from './pdf.ts'
import type { DetailCertificat } from './types.ts'

/** Un certificat : texte imprimé, impressions successives, réimpression et annulation (CER-07, CER-08). */
export default function PageCertificat() {
  const { id } = useParams()
  const { donnees: d, erreur, recharger } = useDonnees<DetailCertificat>(`/api/agrement/certificats/${id}`)
  const [dialogue, setDialogue] = useState<'reimprimer' | 'annuler' | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!d) return <p className="chargement">Chargement…</p>
  const c = d.certificat

  return (
    <section>
      <p><Link to="/agrement/certificats">← Registre des certificats</Link></p>
      <div className="titre-page">
        <h1>Certificat n° {c.numero}</h1>
        <PastilleCertificat statut={c.statut} />
      </div>
      <dl className="fiche">
        <dt>Compagnie</dt><dd><Link to={`/agrement/compagnies/${c.compagnieId}`}>{c.raisonSociale}</Link></dd>
        <dt>Type</dt><dd>{c.typeLibelle}</dd>
        <dt>Émis le</dt><dd>{dateFr(c.dateEmission)}</dd>
        <dt>Signataire</dt><dd>{d.signataireNom}, {d.signataireFonction}</dd>
        {d.motifAnnulation && (<><dt>Annulé le</dt><dd>{dateHeureFr(d.annuleLe)} : {d.motifAnnulation}</dd></>)}
      </dl>
      <div className="barre-actions">
        {d.actions.includes('REIMPRIMER') && <button onClick={() => setDialogue('reimprimer')}>Réimprimer (duplicata)</button>}
        {d.actions.includes('ANNULER') && <button className="secondaire" onClick={() => setDialogue('annuler')}>Annuler le certificat</button>}
      </div>
      {message && <p className="alerte alerte-succes" role="status">{message}</p>}
      {erreurAction && <p className="alerte alerte-erreur" role="alert">{erreurAction}</p>}

      <h2>{d.titre}</h2>
      <div className="texte-certificat">{d.texte}</div>
      {d.mentionBas && <p className="discret">{d.mentionBas}</p>}

      <h2>Impressions</h2>
      <table className="tableau">
        <thead><tr><th>Le</th><th>Nature</th><th>Motif</th><th>Empreinte SHA-256 du PDF</th></tr></thead>
        <tbody>
          {d.impressions.map((i) => (
            <tr key={i.id}>
              <td>{dateHeureFr(i.imprimeLe)}</td>
              <td>{i.nature === 'ORIGINAL' ? 'Original' : 'Duplicata'}</td>
              <td>{i.motif}</td>
              <td className="empreinte">{i.empreinteSha256}</td>
            </tr>
          ))}
        </tbody>
      </table>

      {dialogue === 'reimprimer' && (
        <DialogueMotif
          titre="Réimprimer le certificat"
          aide="Le duplicata porte le même numéro et la mention DUPLICATA. La réimpression est inscrite au registre."
          bouton="Réimprimer"
          onFermer={() => setDialogue(null)}
          onEnvoyer={async (motif) => {
            setErreurAction(null)
            await ouvrirPdf(`/api/agrement/certificats/${c.id}/reimpression`, { motif })
            setDialogue(null)
            setMessage('Duplicata produit.')
            recharger()
          }}
        />
      )}
      {dialogue === 'annuler' && (
        <DialogueMotif
          titre="Annuler le certificat"
          aide="Le certificat reste au registre avec le statut Annulé ; son numéro n'est jamais réattribué. Un nouveau certificat pourra être généré."
          bouton="Annuler le certificat"
          onFermer={() => setDialogue(null)}
          onEnvoyer={async (motif) => {
            await api.post(`/api/agrement/certificats/${c.id}/annulation`, { motif, version: c.version })
            setDialogue(null)
            recharger()
          }}
        />
      )}
    </section>
  )
}
