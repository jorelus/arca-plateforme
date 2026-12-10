import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import { ACCES_PATRIMOINE } from './acces.ts'
import {
  DialogueAffectation,
  DialogueFinMaintenance,
  DialogueMaintenance,
  DialogueReforme,
  DialogueRestitution,
} from './DialoguesBien.tsx'
import FormulaireBien from './FormulaireBien.tsx'
import PiecesMaintenance from './PiecesMaintenance.tsx'
import {
  LIBELLES_NATURE,
  LIBELLES_STATUT_BIEN,
  LIBELLES_STATUT_INTERVENTION,
  type FicheBien,
  type Intervention,
  type Maintenance,
} from './types.ts'

type Fenetre = 'modifier' | 'affecter' | 'restituer' | 'reformer' | 'maintenance' | null

const montant = (n: number | null) => (n == null ? '' : `${n.toLocaleString('fr-FR')} HTG`)

/** Fiche d'un bien : caractéristiques, affectations, maintenances, demandes et étiquette. */
export default function PageBien() {
  const { id } = useParams()
  const { aPermission } = useAuth()
  const [version, setVersion] = useState(0)
  const { donnees: bien, erreur } = useDonnees<FicheBien>(`/api/patrimoine/biens/${id}?v=${version}`)
  const { donnees: maintenances } = useDonnees<Maintenance[]>(`/api/patrimoine/biens/${id}/maintenances?v=${version}`)
  const { donnees: interventions } = useDonnees<Intervention[]>(`/api/patrimoine/biens/${id}/interventions?v=${version}`)
  const [fenetre, setFenetre] = useState<Fenetre>(null)
  const [fin, setFin] = useState<Maintenance | null>(null)
  const [pieces, setPieces] = useState<Maintenance | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!bien) return <p className="chargement">Chargement…</p>
  const gerer = bien.modifiable && ACCES_PATRIMOINE.gerer.some(aPermission)
  const actif = bien.statut !== 'REFORME'
  const fermer = () => setFenetre(null)
  const fait = () => {
    setFenetre(null)
    setFin(null)
    setVersion((v) => v + 1)
  }
  const ligne = (libelle: string, valeur: string | null | undefined) =>
    valeur ? (
      <>
        <dt>{libelle}</dt>
        <dd>{valeur}</dd>
      </>
    ) : null

  return (
    <section>
      <div className="titre-page">
        <h1>
          {bien.numeroInventaire} <span className="pastille">{LIBELLES_STATUT_BIEN[bien.statut]}</span>
        </h1>
        {gerer && (
          <div className="barre-actions">
            <button className="secondaire" onClick={() => setFenetre('modifier')}>
              Modifier
            </button>
            {actif && !bien.affectationEnCours && (
              <button className="secondaire" onClick={() => setFenetre('affecter')}>
                Affecter
              </button>
            )}
            {bien.affectationEnCours && (
              <button className="secondaire" onClick={() => setFenetre('restituer')}>
                Enregistrer la restitution
              </button>
            )}
            {actif && (
              <button className="secondaire" onClick={() => setFenetre('maintenance')}>
                Enregistrer une maintenance
              </button>
            )}
            <Link className="bouton secondaire" to={`/patrimoine/etiquettes?biens=${bien.id}`}>
              Imprimer l'étiquette
            </Link>
            {actif && (
              <button className="secondaire" onClick={() => setFenetre('reformer')}>
                Réformer
              </button>
            )}
          </div>
        )}
      </div>
      <p className="aide">
        {bien.designation} – {bien.categorie}
        {bien.numeroRepris && " (numéro repris d'un inventaire existant)"}
      </p>

      <div className="grille-2">
        <dl className="fiche">
          {ligne('Marque et modèle', [bien.marque, bien.modele].filter(Boolean).join(' '))}
          {ligne('Numéro de série', bien.numeroSerie)}
          {ligne('Service gestionnaire', bien.direction)}
          {ligne('Lieu', bien.lieu)}
          {ligne("Date d'achat", dateFr(bien.dateAchat))}
          {ligne('Fournisseur', bien.fournisseur)}
          {ligne("Valeur d'achat", montant(bien.valeurAchat))}
          {ligne('Fin de garantie', dateFr(bien.finGarantie))}
          {ligne('Nom sur le réseau', bien.nomReseau)}
          {ligne('Adresse MAC', bien.adresseMac)}
          {ligne("Système d'exploitation", bien.systemeExploitation)}
          {ligne('Processeur', bien.processeur)}
          {ligne('Mémoire', bien.memoire)}
          {ligne('Stockage', bien.stockage)}
          {ligne('Observations', bien.observations)}
          {bien.dateReforme &&
            ligne('Réforme', `${dateFr(bien.dateReforme)}, décision ${bien.decisionReforme}${bien.motifReforme ? ` : ${bien.motifReforme}` : ''}`)}
        </dl>
        <div>
          <img
            className="qr"
            src={`/api/patrimoine/biens/${bien.id}/qr`}
            alt={`Code QR de ${bien.numeroInventaire}`}
            width={160}
            height={160}
          />
          <p className="discret">Le code QR porte le numéro d'inventaire.</p>
        </div>
      </div>

      <h2>Affectation</h2>
      {bien.affectationEnCours ? (
        <p>
          Confié à <strong>{bien.affectationEnCours.beneficiaire}</strong> depuis le {dateFr(bien.affectationEnCours.dateDebut)}.
        </p>
      ) : (
        <p className="discret">Non affecté.</p>
      )}
      {bien.historique.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Bénéficiaire</th>
              <th>Du</th>
              <th>Au</th>
              <th>Observations</th>
            </tr>
          </thead>
          <tbody>
            {bien.historique.map((a) => (
              <tr key={a.id}>
                <td>{a.beneficiaire}</td>
                <td>{dateFr(a.dateDebut)}</td>
                <td>{a.dateFin ? dateFr(a.dateFin) : 'En cours'}</td>
                <td>{[a.observations, a.observationsFin].filter(Boolean).join(' / ')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <h2>Maintenances</h2>
      {maintenances && maintenances.length === 0 && <p className="discret">Aucune maintenance.</p>}
      {maintenances && maintenances.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Nature</th>
              <th>Du</th>
              <th>Au</th>
              <th>Prestataire</th>
              <th>Travaux</th>
              <th>Coût</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {maintenances.map((m) => (
              <tr key={m.id}>
                <td>{LIBELLES_NATURE[m.nature]}</td>
                <td>{dateFr(m.dateDebut)}</td>
                <td>{m.dateFin ? dateFr(m.dateFin) : 'En cours'}</td>
                <td>{m.prestataire ?? 'En interne'}</td>
                <td>{m.description}</td>
                <td>{montant(m.cout)}</td>
                <td className="actions-ligne">
                  <button className="lien" onClick={() => setPieces(m)}>
                    Pièces
                  </button>
                  {gerer && !m.dateFin && (
                    <button className="lien" onClick={() => setFin(m)}>
                      Terminer
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <h2>Demandes d'intervention</h2>
      {interventions && interventions.length === 0 && <p className="discret">Aucune demande.</p>}
      {interventions && interventions.length > 0 && (
        <table className="tableau">
          <thead>
            <tr>
              <th>Date</th>
              <th>Objet</th>
              <th>Demandeur</th>
              <th>État</th>
              <th>Résolution</th>
            </tr>
          </thead>
          <tbody>
            {interventions.map((i) => (
              <tr key={i.id}>
                <td>{dateHeureFr(i.creeLe)}</td>
                <td>{i.objet}</td>
                <td>{i.demandeur}</td>
                <td>{LIBELLES_STATUT_INTERVENTION[i.statut]}</td>
                <td>{i.resolution}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {fenetre === 'modifier' && <FormulaireBien bien={bien} onFermer={fermer} onEnregistre={fait} />}
      {fenetre === 'affecter' && <DialogueAffectation bien={bien} onFermer={fermer} onFait={fait} />}
      {fenetre === 'restituer' && <DialogueRestitution bien={bien} onFermer={fermer} onFait={fait} />}
      {fenetre === 'reformer' && <DialogueReforme bien={bien} onFermer={fermer} onFait={fait} />}
      {fenetre === 'maintenance' && (
        <DialogueMaintenance bien={bien} interventions={interventions ?? []} onFermer={fermer} onFait={fait} />
      )}
      {fin && <DialogueFinMaintenance maintenance={fin} onFermer={() => setFin(null)} onFait={fait} />}
      {pieces && (
        <PiecesMaintenance maintenance={pieces} gerer={gerer && !pieces.dateFin} onFermer={() => setPieces(null)} />
      )}
    </section>
  )
}
