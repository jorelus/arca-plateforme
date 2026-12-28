import { useState } from 'react'
import { Link } from 'react-router-dom'
import { requete } from '../api/client.ts'
import { messageErreur } from '../composants/outils.ts'
import type { RapportImport } from './types.ts'

/** Nombre suivi du mot accordé. */
const pluriel = (n: number, un: string, plusieurs: string) => `${n} ${n > 1 ? plusieurs : un}`

/** Reprise d'un inventaire Excel (INF-10, D-23) : vérification d'abord, puis import tout ou rien. */
export default function PageImport() {
  const [fichier, setFichier] = useState<File | null>(null)
  const [rapport, setRapport] = useState<RapportImport | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [envoi, setEnvoi] = useState(false)

  // Envoie le fichier : en simulation pour le vérifier, puis pour de bon.
  const envoyer = async (simulation: boolean) => {
    if (!fichier) return
    setErreur(null)
    setEnvoi(true)
    const donnees = new FormData()
    donnees.append('fichier', fichier)
    try {
      setRapport(await requete<RapportImport>('POST', `/api/patrimoine/imports?simulation=${simulation}`, donnees))
    } catch (e) {
      setErreur(messageErreur(e))
    } finally {
      setEnvoi(false)
    }
  }
  const pret = rapport?.simulation && rapport.erreurs.length === 0

  return (
    <section>
      <div className="titre-page">
        <h1>Importer un inventaire</h1>
      </div>
      <ol>
        <li>
          Téléchargez le <a href="/api/patrimoine/imports/modele">classeur modèle</a> et recopiez-y votre inventaire, une
          ligne par bien. Gardez vos numéros d'inventaire : ils sont conservés. Laissez la case vide pour un numéro
          généré.
        </li>
        <li>Choisissez le fichier, puis « Vérifier ». Rien n'est enregistré à cette étape.</li>
        <li>S'il n'y a aucune erreur, « Importer » crée tous les biens. À la moindre erreur, rien n'est créé.</li>
      </ol>
      <div className="filtres">
        <label>
          Fichier Excel (.xlsx)
          <input
            type="file"
            accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            onChange={(e) => {
              setFichier(e.target.files?.[0] ?? null)
              setRapport(null)
            }}
          />
        </label>
        <button className="secondaire" disabled={!fichier || envoi} onClick={() => envoyer(true)}>
          Vérifier
        </button>
        <button disabled={!pret || envoi} onClick={() => envoyer(false)}>
          Importer
        </button>
      </div>
      {erreur && (
        <p className="alerte alerte-erreur" role="alert">
          {erreur}
        </p>
      )}
      {rapport && rapport.erreurs.length > 0 && (
        <>
          <p className="alerte alerte-erreur" role="alert">
            {`${pluriel(rapport.erreurs.length, 'erreur', 'erreurs')} sur ${pluriel(rapport.lignes, 'ligne', 'lignes')}. `}
            Corrigez le fichier puis vérifiez-le de nouveau ; rien n'a été créé.
          </p>
          <table className="tableau">
            <thead>
              <tr>
                <th>Ligne</th>
                <th>Erreur</th>
              </tr>
            </thead>
            <tbody>
              {rapport.erreurs.map((e, i) => (
                <tr key={i}>
                  <td>{e.ligne || '—'}</td>
                  <td>{e.message}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
      {pret && (
        <p className="alerte alerte-info">
          {`${pluriel(rapport.lignes, 'ligne vérifiée', 'lignes vérifiées')}, aucune erreur. Vous pouvez importer.`}
        </p>
      )}
      {rapport && !rapport.simulation && rapport.erreurs.length === 0 && (
        <p className="alerte alerte-info">
          {`${pluriel(rapport.numerosCrees.length, 'bien créé', 'biens créés')}, dont ${pluriel(rapport.affectations, 'affecté', 'affectés')} à un agent. `}
          <Link to="/patrimoine/biens">Voir les biens</Link>
        </p>
      )}
    </section>
  )
}
