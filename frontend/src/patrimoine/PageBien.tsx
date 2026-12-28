import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth.ts'
import { CarteFiche, EnteteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import type { NomIcone } from '../composants/Icone.tsx'
import { DialogueFactures, EtatFacture, Factures } from '../composants/Factures.tsx'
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
import ReceptionObjet from '../composants/ReceptionObjet.tsx'
import { useReceptions } from '../composants/receptions.ts'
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

/** Montant en gourdes ; vide si inconnu. */
const montant = (n: number | null) => (n == null ? '' : `${n.toLocaleString('fr-FR')} HTG`)

/** Couleur du bandeau selon l'état du bien. */
const TEINTE_STATUT: Record<FicheBien['statut'], Teinte> = { EN_SERVICE: 'sarcelle', EN_REPARATION: 'ambre', REFORME: 'brique' }

/** Garantie : encore couverte, bientôt échue (90 jours) ou échue. */
function etatGarantie(fin: string | null): { texte: string; teinte: Teinte } {
  if (!fin) return { texte: '—', teinte: 'bleu' }
  const jours = Math.round((new Date(fin).getTime() - Date.now()) / 86_400_000)
  if (jours < 0) return { texte: 'Échue', teinte: 'brique' }
  if (jours <= 90) return { texte: `${jours} j restants`, teinte: 'ambre' }
  return { texte: `Jusqu'au ${dateFr(fin)}`, teinte: 'vert' }
}

/** Fiche d'un bien : caractéristiques, affectations, maintenances, demandes et étiquette. */
export default function PageBien() {
  const { id } = useParams()
  const { aPermission } = useAuth()
  const [version, setVersion] = useState(0)
  const { donnees: bien, erreur } = useDonnees<FicheBien>(`/api/patrimoine/biens/${id}?v=${version}`)
  const { donnees: maintenances } = useDonnees<Maintenance[]>(`/api/patrimoine/biens/${id}/maintenances?v=${version}`)
  const { donnees: interventions } = useDonnees<Intervention[]>(`/api/patrimoine/biens/${id}/interventions?v=${version}`)
  const receptions = useReceptions('affectations', bien?.historique.map((a) => a.id))
  // Bien qui vient d'être confié : la personne est là, on la fait signer tout de suite.
  const [aFaireSigner, setAFaireSigner] = useState<number | null>(null)
  const [fenetre, setFenetre] = useState<Fenetre>(null)
  const [fin, setFin] = useState<Maintenance | null>(null)
  const [pieces, setPieces] = useState<Maintenance | null>(null)
  const [factures, setFactures] = useState<Maintenance | null>(null)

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
  const enCours = maintenances?.filter((m) => !m.dateFin).length ?? 0
  const ouvertes = interventions?.filter((i) => i.statut === 'OUVERTE' || i.statut === 'EN_COURS').length ?? 0
  const garantie = etatGarantie(bien.finGarantie)
  const icone: NomIcone = bien.champsInformatiques ? 'ordinateur' : 'etiquette'

  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/patrimoine/biens">Biens</Link>
        <span>{bien.numeroInventaire}</span>
      </nav>
      <EnteteFiche
        icone={icone}
        teinte={TEINTE_STATUT[bien.statut]}
        surtitre={`${bien.categorie}${bien.numeroRepris ? " · numéro repris d'un inventaire existant" : ''}`}
        titre={bien.numeroInventaire}
        sousTitre={[bien.designation, [bien.marque, bien.modele].filter(Boolean).join(' ')].filter(Boolean).join(' · ')}
        pastilles={
          <>
            <span className="pastille">
              <span className="point" aria-hidden="true" />
              {LIBELLES_STATUT_BIEN[bien.statut]}
            </span>
            {bien.direction && <span className="pastille">{bien.direction}</span>}
          </>
        }
        annexe={
          <img
            className="qr"
            src={`/api/patrimoine/biens/${bien.id}/qr`}
            alt={`Code QR de ${bien.numeroInventaire}`}
            width={96}
            height={96}
          />
        }
        actions={
          gerer && (
            <>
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
              <Link className="bouton bouton-secondaire" to={`/patrimoine/etiquettes?biens=${bien.id}`}>
                Imprimer l'étiquette
              </Link>
              {actif && (
                <button className="secondaire" onClick={() => setFenetre('reformer')}>
                  Réformer
                </button>
              )}
            </>
          )
        }
        tuiles={
          <>
            <Tuile libelle="Confié à" icone="personne" teinte="bleu">
              {bien.affectationEnCours ? bien.affectationEnCours.beneficiaire : <span className="non-renseigne">Personne</span>}
            </Tuile>
            <Tuile libelle="Lieu" icone="lieu" teinte="violet">
              {bien.lieu ?? <span className="non-renseigne">Non précisé</span>}
            </Tuile>
            <Tuile libelle="Valeur d'achat" icone="argent" teinte="vert">
              {bien.valeurAchat == null ? '—' : montant(bien.valeurAchat)}
            </Tuile>
            <Tuile libelle="Garantie" icone="bouclier" teinte={garantie.teinte}>
              {garantie.texte}
            </Tuile>
            <Tuile libelle="Maintenances en cours" icone="outil" teinte={enCours > 0 ? 'ambre' : 'sarcelle'}>
              {enCours}
            </Tuile>
          </>
        }
      />

      <div className="grille-cartes">
        <CarteFiche titre="Identification" icone="etiquette" teinte="bleu" sousTitre="Ce qui distingue ce bien">
          <Ligne libelle="Désignation">{bien.designation}</Ligne>
          <Ligne libelle="Catégorie">{bien.categorie}</Ligne>
          <Ligne libelle="Marque et modèle">{[bien.marque, bien.modele].filter(Boolean).join(' ')}</Ligne>
          <Ligne libelle="Numéro de série">{bien.numeroSerie && <code>{bien.numeroSerie}</code>}</Ligne>
        </CarteFiche>
        <CarteFiche titre="Acquisition" icone="argent" teinte="vert" sousTitre="Achat et garantie">
          <Ligne libelle="Date d'achat">{dateFr(bien.dateAchat)}</Ligne>
          <Ligne libelle="Fournisseur">{bien.fournisseur}</Ligne>
          <Ligne libelle="Valeur d'achat">{montant(bien.valeurAchat)}</Ligne>
          <Ligne libelle="Fin de garantie">{dateFr(bien.finGarantie)}</Ligne>
        </CarteFiche>
        <CarteFiche titre="Emplacement" icone="lieu" teinte="violet" sousTitre="Où il se trouve, qui le gère">
          <Ligne libelle="Service gestionnaire">{bien.direction}</Ligne>
          <Ligne libelle="Lieu">{bien.lieu}</Ligne>
          <Ligne libelle="Observations">{bien.observations}</Ligne>
          {bien.dateReforme && (
            <Ligne libelle="Réforme">
              {`${dateFr(bien.dateReforme)}, décision ${bien.decisionReforme}${bien.motifReforme ? ` : ${bien.motifReforme}` : ''}`}
            </Ligne>
          )}
        </CarteFiche>
        {bien.champsInformatiques && (
          <CarteFiche titre="Caractéristiques informatiques" icone="puce" teinte="sarcelle" sousTitre="Réseau et configuration">
            <Ligne libelle="Nom sur le réseau">{bien.nomReseau && <code>{bien.nomReseau}</code>}</Ligne>
            <Ligne libelle="Adresse MAC">{bien.adresseMac && <code>{bien.adresseMac}</code>}</Ligne>
            <Ligne libelle="Système">{bien.systemeExploitation}</Ligne>
            <Ligne libelle="Processeur">{bien.processeur}</Ligne>
            <Ligne libelle="Mémoire">{bien.memoire}</Ligne>
            <Ligne libelle="Stockage">{bien.stockage}</Ligne>
          </CarteFiche>
        )}
      </div>

      <div className="grille-cartes grille-cartes-larges">
        <CarteFiche titre="Facture d'achat" icone="argent" teinte="vert" sousTitre="Scan ou photo de la facture" libre className="pleine">
          <Factures url={`/api/patrimoine/biens/${bien.id}/factures`} gerer={gerer} />
        </CarteFiche>

        <CarteFiche
          titre="Affectation"
          icone="personne"
          teinte="bleu"
          sousTitre={`${bien.historique.length} affectation${bien.historique.length > 1 ? 's' : ''} au total`}
          libre
          className="pleine"
        >
          {bien.affectationEnCours ? (
            <p className="encart-teinte">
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
                  <th>Réception</th>
                </tr>
              </thead>
              <tbody>
                {bien.historique.map((a) => (
                  <tr key={a.id}>
                    <td>{a.beneficiaire}</td>
                    <td>{dateFr(a.dateDebut)}</td>
                    <td>{a.dateFin ? dateFr(a.dateFin) : <span className="pastille pastille-statut-actif">En cours</span>}</td>
                    <td>{[a.observations, a.observationsFin].filter(Boolean).join(' / ')}</td>
                    <td>
                      <ReceptionObjet objet="affectations" etat={receptions.etat(a.id)} ouvrir={a.id === aFaireSigner} onFait={receptions.recharger} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </CarteFiche>

        <CarteFiche
          titre="Maintenances"
          icone="outil"
          teinte="ambre"
          sousTitre={enCours > 0 ? `${enCours} en cours` : 'Aucune en cours'}
          libre
          className="pleine"
        >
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
                  <th>Facture</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {maintenances.map((m) => (
                  <tr key={m.id}>
                    <td>{LIBELLES_NATURE[m.nature]}</td>
                    <td>{dateFr(m.dateDebut)}</td>
                    <td>{m.dateFin ? dateFr(m.dateFin) : <span className="pastille pastille-attente">En cours</span>}</td>
                    <td>{m.prestataire ?? 'En interne'}</td>
                    <td>{m.description}</td>
                    <td>{montant(m.cout)}</td>
                    <td>
                      <EtatFacture
                        nombre={m.factures}
                        gerer={gerer}
                        attendue={m.prestataire != null || (m.cout ?? 0) > 0}
                        onOuvrir={() => setFactures(m)}
                      />
                    </td>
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
        </CarteFiche>

        <CarteFiche
          titre="Demandes d'intervention"
          icone="alerte"
          teinte="brique"
          sousTitre={ouvertes > 0 ? `${ouvertes} à traiter` : 'Rien à traiter'}
          libre
          className="pleine"
        >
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
                    <td>
                      <span className={`pastille pastille-intervention-${i.statut.toLowerCase()}`}>
                        {LIBELLES_STATUT_INTERVENTION[i.statut]}
                      </span>
                    </td>
                    <td>{i.resolution}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </CarteFiche>
      </div>

      {fenetre === 'modifier' && <FormulaireBien bien={bien} onFermer={fermer} onEnregistre={fait} />}
      {fenetre === 'affecter' && (
        <DialogueAffectation
          bien={bien}
          onFermer={fermer}
          onFait={(a) => {
            setAFaireSigner(a.id)
            fait()
          }}
        />
      )}
      {fenetre === 'restituer' && <DialogueRestitution bien={bien} onFermer={fermer} onFait={fait} />}
      {fenetre === 'reformer' && <DialogueReforme bien={bien} onFermer={fermer} onFait={fait} />}
      {fenetre === 'maintenance' && (
        <DialogueMaintenance bien={bien} interventions={interventions ?? []} onFermer={fermer} onFait={fait} />
      )}
      {fin && <DialogueFinMaintenance maintenance={fin} onFermer={() => setFin(null)} onFait={fait} />}
      {factures && (
        <DialogueFactures
          titre="Facture de la maintenance"
          resume={[dateFr(factures.dateFin ?? factures.dateDebut), factures.prestataire, montant(factures.cout)].filter(Boolean).join(' · ')}
          url={`/api/patrimoine/maintenances/${factures.id}/factures`}
          gerer={gerer}
          onFermer={() => setFactures(null)}
          onChange={() => setVersion((v) => v + 1)}
        />
      )}
      {pieces && (
        <PiecesMaintenance maintenance={pieces} gerer={gerer && !pieces.dateFin} onFermer={() => setPieces(null)} />
      )}
    </section>
  )
}
