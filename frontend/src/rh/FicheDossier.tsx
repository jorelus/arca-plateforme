import { useState, type ReactNode } from 'react'
import ChoixPhoto from '../composants/ChoixPhoto.tsx'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { ancienneteTexte, tailleTexte } from './outils.ts'
import {
  LIBELLES_CATEGORIE_PIECE,
  LIBELLES_MOTIF_DEPART,
  LIBELLES_ETAT_CIVIL,
  LIBELLES_NIVEAU_ETUDE,
  LIBELLES_STATUT_AGENT,
  LIBELLES_STATUT_EMPLOI,
  type CategoriePiece,
  type DossierVue,
  type PeriodeVue,
  type PieceVue,
  type Solde,
} from './types.ts'

/** Identité, carrière, soldes de congé et pièces d'un dossier ; les actions de gestion viennent en plus. */
export default function FicheDossier({
  dossier,
  actionsIdentite,
  actionsCarriere,
  actionsPeriode,
  actionsPieces,
  actionsPiece,
  actionsSoldes,
  versionPieces = 0,
  versionSoldes = 0,
  photoModifiable = false,
  onPhotoModifiee = () => {},
}: {
  dossier: DossierVue
  actionsIdentite?: ReactNode
  actionsCarriere?: ReactNode
  actionsPieces?: ReactNode
  actionsPiece?: (p: PieceVue) => ReactNode
  actionsPeriode?: (p: PeriodeVue) => ReactNode
  actionsSoldes?: ReactNode
  versionPieces?: number
  versionSoldes?: number
  photoModifiable?: boolean
  onPhotoModifiee?: () => void
}) {
  const a = dossier.agent
  const [nature, setNature] = useState<CategoriePiece | ''>('')
  const { donnees: soldes } = useDonnees<Solde[]>(`/api/rh/agents/${a.id}/soldes?v=${versionSoldes}`)
  const { donnees: pieces, erreur: erreurPieces } = useDonnees<PieceVue[]>(`/api/rh/agents/${a.id}/pieces?v=${versionPieces}`)

  return (
    <>
      <section>
        <div className="titre-page">
          <h2>Identité et affectation</h2>
          {actionsIdentite}
        </div>
        <ChoixPhoto
          id={a.id}
          prenom={a.prenom}
          nom={a.nom}
          version={a.photoVersion}
          url={`/api/rh/agents/${a.id}/photo`}
          image={`/api/rh/agents/${a.id}/photo`}
          modifiable={photoModifiable}
          onModifiee={onPhotoModifiee}
          aide="Photo du dossier, visible de l'agent et des gestionnaires RH. JPEG, PNG ou WebP."
        />
        <dl className="fiche">
          <dt>Matricule</dt>
          <dd>{a.matricule}</dd>
          <dt>Nom et prénom</dt>
          <dd>
            {a.nom} {a.prenom}
          </dd>
          <dt>Sexe</dt>
          <dd>{a.sexe === 'F' ? 'Féminin' : a.sexe === 'M' ? 'Masculin' : '—'}</dd>
          <dt>Naissance</dt>
          <dd>
            {dateFr(a.dateNaissance) || '—'}
            {a.communeNaissance &&
              ` à ${a.communeNaissance.libelle} (arrondissement de ${a.communeNaissance.arrondissement}, ${a.communeNaissance.departementLibelle})`}
            {!a.communeNaissance && a.lieuNaissance && ` à ${a.lieuNaissance}`}
          </dd>
          <dt>État civil</dt>
          <dd>{a.etatCivil ? LIBELLES_ETAT_CIVIL[a.etatCivil] : <span className="discret">Non renseigné</span>}</dd>
          <dt>NIF / NINU</dt>
          <dd>{[a.nif, a.ninu].filter(Boolean).join(' / ') || '—'}</dd>
          <dt>Téléphone</dt>
          <dd>{a.telephone || '—'}</dd>
          <dt>Courriel</dt>
          <dd>{a.courriel || '—'}</dd>
          <dt>Adresse</dt>
          <dd>{a.adresse || '—'}</dd>
          <dt>Personne à prévenir</dt>
          <dd>{[a.personneAPrevenir, a.telephoneUrgence].filter(Boolean).join(', ') || '—'}</dd>
          <dt>Poste</dt>
          <dd>{a.poste || '—'}</dd>
          <dt>Affectation</dt>
          <dd>{a.direction}</dd>
          <dt>Statut d'emploi</dt>
          <dd>
            {LIBELLES_STATUT_EMPLOI[a.statutEmploi]}
            {a.statutEmploi === 'CONSULTANT' &&
              ` ; congé annuel du contrat : ${a.congeAnnuelContrat ?? 0} jour${(a.congeAnnuelContrat ?? 0) > 1 ? 's' : ''} par exercice`}
          </dd>
          <dt>Niveau d'étude</dt>
          <dd>
            {a.niveauEtude ? LIBELLES_NIVEAU_ETUDE[a.niveauEtude] : <span className="discret">Non renseigné</span>}
            {a.diplome && ` – ${a.diplome}`}
          </dd>
          <dt>Compte bancaire</dt>
          <dd>{a.banque ? `${a.banque}${a.numeroCompte ? `, n° ${a.numeroCompte}` : ''}` : <span className="discret">Non renseigné</span>}</dd>
          <dt>Entrée à l'ARCA</dt>
          <dd>{dateFr(a.dateEntree)}</dd>
          <dt>Ancienneté</dt>
          <dd>{ancienneteTexte(dossier.anciennete)}</dd>
          <dt>Situation</dt>
          <dd>
            {LIBELLES_STATUT_AGENT[a.statut]}
            {a.dateDepart && ` (départ le ${dateFr(a.dateDepart)}`}
            {a.motifDepart && `, ${LIBELLES_MOTIF_DEPART[a.motifDepart].toLowerCase()}`}
            {a.dateDepart && ')'}
            {a.departClotureLe && ` ; dossier clos le ${dateHeureFr(a.departClotureLe)}`}
          </dd>
          <dt>Compte de la plateforme</dt>
          <dd>{a.compte ?? 'Aucun'}</dd>
        </dl>
      </section>

      <section>
        <div className="titre-page">
          <h2>Carrière</h2>
          {actionsCarriere}
        </div>
        {dossier.periodes.length === 0 ? (
          <p className="discret">Aucune période saisie : l'ancienneté court depuis la date d'entrée.</p>
        ) : (
          <table className="tableau">
            <thead>
              <tr>
                <th>Du</th>
                <th>Au</th>
                <th>Statut</th>
                <th>Poste</th>
                <th>Affectation</th>
                <th>Acte</th>
                {actionsPeriode && <th />}
              </tr>
            </thead>
            <tbody>
              {dossier.periodes.map((p) => (
                <tr key={p.id}>
                  <td>{dateFr(p.dateDebut)}</td>
                  <td>{dateFr(p.dateFin) || 'en cours'}</td>
                  <td>{LIBELLES_STATUT_EMPLOI[p.statutEmploi]}</td>
                  <td>{p.poste}</td>
                  <td>{p.direction}</td>
                  <td>{p.acte}</td>
                  {actionsPeriode && <td>{actionsPeriode(p)}</td>}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      <section>
        <div className="titre-page">
          <h2>Soldes de congé</h2>
          {actionsSoldes}
        </div>
        {soldes && soldes.length === 0 && <p className="discret">Aucun type de congé décompté.</p>}
        {soldes && soldes.length > 0 && (
          <table className="tableau">
            <thead>
              <tr>
                <th>Type</th>
                <th>Exercice</th>
                <th>Acquis</th>
                <th>Report</th>
                <th>Pris</th>
                <th>En attente</th>
                <th>Restant</th>
              </tr>
            </thead>
            <tbody>
              {soldes.map((s) => (
                <tr key={`${s.typeId}-${s.exercice}`}>
                  <td>{s.type}</td>
                  <td>{s.libelleExercice}</td>
                  <td>{s.acquis}</td>
                  <td>{s.report}</td>
                  <td>{s.pris}</td>
                  <td>{s.enAttente}</td>
                  <td>
                    <strong>{s.restant}</strong>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      <section>
        <div className="titre-page">
          <h2>Pièces du dossier</h2>
          {actionsPieces}
        </div>
        {erreurPieces && <p className="alerte alerte-erreur">{erreurPieces}</p>}
        {pieces && pieces.length === 0 && <p className="discret">Aucune pièce.</p>}
        {pieces && pieces.length > 0 && (
          <>
            <div className="filtres">
              <label>
                Nature
                <select value={nature} onChange={(e) => setNature(e.target.value as CategoriePiece | '')}>
                  <option value="">Toutes ({pieces.length})</option>
                  {(Object.keys(LIBELLES_CATEGORIE_PIECE) as CategoriePiece[])
                    .filter((c) => pieces.some((p) => p.categorie === c))
                    .map((c) => (
                      <option key={c} value={c}>
                        {LIBELLES_CATEGORIE_PIECE[c]} ({pieces.filter((p) => p.categorie === c).length})
                      </option>
                    ))}
                </select>
              </label>
            </div>
            <table className="tableau">
              <thead>
                <tr>
                  <th>Pièce</th>
                  <th>Nature</th>
                  <th>Date et référence</th>
                  <th>Fichier</th>
                  <th>Ajoutée le</th>
                  {actionsPiece && <th />}
                </tr>
              </thead>
              <tbody>
                {pieces
                  .filter((p) => !nature || p.categorie === nature)
                  .map((p) => (
                    <tr key={p.id}>
                      <td>
                        <a href={`/api/rh/agents/${a.id}/pieces/${p.id}/fichier`}>{p.libelle}</a>
                      </td>
                      <td>{LIBELLES_CATEGORIE_PIECE[p.categorie]}</td>
                      <td>{[dateFr(p.dateDocument), p.reference].filter(Boolean).join(', ')}</td>
                      <td className="discret">
                        {p.nomFichier} ({tailleTexte(p.taille)})
                      </td>
                      <td>{dateHeureFr(p.ajouteeLe)}</td>
                      {actionsPiece && <td>{actionsPiece(p)}</td>}
                    </tr>
                  ))}
              </tbody>
            </table>
          </>
        )}
      </section>
    </>
  )
}
