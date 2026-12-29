import { useState, type ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import Dialogue from '../composants/Dialogue.tsx'
import { CarteFiche, EnteteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import Icone, { type NomIcone } from '../composants/Icone.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { BonsDuVehicule } from './Bons.tsx'
import { CoutsDuVehicule } from './Couts.tsx'
import { ControlesDuVehicule } from './ControleVehicule.tsx'
import { DialogueFrequences } from './ChampsFrequences.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { DialogueDemandeReparation } from './DialoguesReparation.tsx'
import { DialogueSignalement, DialogueTraitement } from './DialogueSignalement.tsx'
import {
  DialogueAffectation,
  DialogueDocument,
  DialogueEntretien,
  DialogueHorsService,
  DialogueFinEntretien,
  DialogueReforme,
  DialogueReleve,
  DialogueRemplacement,
  DialogueRestitution,
} from './DialoguesVehicule.tsx'
import { dateHeure, htg, km, quand } from './formats.ts'
import FormulaireVehicule from './FormulaireVehicule.tsx'
import { PastilleDemande, PastilleEtat } from './Pastilles.tsx'
import PiecesEntretien from './PiecesEntretien.tsx'
import { FichiersJoints } from './FichiersJoints.tsx'
import { IncidentsDuVehicule } from './Incidents.tsx'
import PhotoVehicule from './PhotoVehicule.tsx'
import {
  LIBELLES_ACQUISITION,
  LIBELLES_CARBURANT,
  LIBELLES_ETAT_RECEPTION,
  LIBELLES_DOCUMENT,
  LIBELLES_ENTRETIEN,
  LIBELLES_OPERATION,
  LIBELLES_ORIGINE,
  LIBELLES_SIGNALEMENT,
  LIBELLES_STATUT,
  LIBELLES_STATUT_ENTRETIEN,
  LIBELLES_TYPE,
  type DocumentVehicule,
  type Entretien,
  type FicheVehicule,
  type Remplacement,
  type Signalement,
} from './types.ts'

type Onglet = 'fiche' | 'missions' | 'affectations' | 'entretiens' | 'incidents' | 'pieces' | 'documents' | 'carburant' | 'cout' | 'compteur'
type Fenetre =
  | { nom: 'horsService' | 'enService' | 'modifier' | 'affecter' | 'restituer' | 'reformer' | 'releve' | 'correction' | 'frequences' | 'signaler' }
  | { nom: 'traiter'; objet: Signalement }
  | { nom: 'reparation'; objet?: Signalement }
  | { nom: 'entretien'; objet?: Entretien }
  | { nom: 'fin' | 'piecesStock'; objet: Entretien }
  | { nom: 'remplacement'; objet?: Remplacement }
  | { nom: 'document'; objet?: DocumentVehicule }
  | { nom: 'scans'; id: number }
  | { nom: 'reception' }
  | { nom: 'suppression'; url: string; message: string }

/** Couleur de la fiche selon l'état du véhicule. */
const TEINTE_STATUT: Record<FicheVehicule['statut'], Teinte> = {
  EN_SERVICE: 'sarcelle',
  EN_ENTRETIEN: 'ambre',
  HORS_SERVICE: 'brique',
  REFORME: 'brique',
}

/** Tableau simple, remplacé par une phrase quand il est vide. */
function Tableau({ colonnes, vide, children }: { colonnes: string[]; vide: string; children: ReactNode[] }) {
  if (children.length === 0) return <p className="discret">{vide}</p>
  return (
    <table className="tableau">
      <thead>
        <tr>
          {colonnes.map((c, i) => (
            <th key={i}>{c}</th>
          ))}
        </tr>
      </thead>
      <tbody>{children}</tbody>
    </table>
  )
}

/** Fiche d'un véhicule, un onglet par sujet. */
export default function PageVehicule() {
  const { id } = useParams()
  const { donnees: v, erreur, recharger } = useDonnees<FicheVehicule>(`/api/vehicules/parc/${id}`)
  const [onglet, setOnglet] = useState<Onglet>('fiche')
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)

  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!v) return <p className="chargement">Chargement…</p>

  const gerer = v.modifiable
  const fermer = () => setFenetre(null)
  const fait = () => {
    setFenetre(null)
    recharger()
  }
  const suite = { onFermer: fermer, onFait: fait }
  // Envoie une action sans formulaire, puis relit la fiche.
  const agir = async (url: string, corps?: unknown) => {
    setErreurAction(null)
    try {
      await api.post(url, corps)
      recharger()
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }
  const alertes = v.echeances.filter((e) => e.etat !== 'A_VENIR')
  const enMission = v.missions.find((m) => m.statut === 'ATTRIBUEE' && new Date(m.depart) <= new Date())
  const assurance = v.echeances.find((e) => e.nature === 'DOCUMENT' && e.libelle.startsWith('Assurance'))
  const prochain = v.echeances.find((e) => e.nature === 'ENTRETIEN_PREVU') ?? v.echeances.find((e) => e.nature === 'ENTRETIEN' || e.nature === 'VIDANGE_INITIALE')
  const aVenir = v.missions.filter((m) => m.statut === 'ATTRIBUEE').length

  const onglets: { cle: Onglet; libelle: string; icone: NomIcone; teinte: Teinte; compte?: number }[] = [
    { cle: 'fiche', libelle: 'Fiche', icone: 'vehicule', teinte: 'sarcelle' },
    { cle: 'missions', libelle: 'Missions', icone: 'lieu', teinte: 'violet', compte: aVenir },
    { cle: 'affectations', libelle: 'Affectations', icone: 'personne', teinte: 'bleu' },
    { cle: 'entretiens', libelle: 'Entretiens', icone: 'outil', teinte: 'ambre', compte: v.entretiens.filter((e) => e.statut !== 'TERMINE').length + (v.signalements ?? []).filter((s) => !s.traiteLe).length },
    { cle: 'incidents', libelle: 'Accidents et pannes', icone: 'alerte', teinte: 'brique', compte: v.echeances.filter((e) => e.nature === 'INCIDENT').length },
    { cle: 'pieces', libelle: 'Pièces changées', icone: 'reglages', teinte: 'violet' },
    { cle: 'documents', libelle: 'Papiers', icone: 'document', teinte: 'bleu' },
    { cle: 'carburant', libelle: 'Carburant', icone: 'carburant', teinte: 'ambre' },
    { cle: 'cout', libelle: 'Coût', icone: 'argent', teinte: 'vert' },
    { cle: 'compteur', libelle: 'Compteur', icone: 'horloge', teinte: 'sarcelle' },
  ]
  const avecScans = v.documents.some((d) => d.scans)
  const papierOuvert = fenetre?.nom === 'scans' ? v.documents.find((d) => d.id === fenetre.id) : undefined
  // Bouton d'ajout, réservé à la logistique.
  const ajouter = (libelle: string, f: Fenetre) => gerer && <button onClick={() => setFenetre(f)}>{libelle}</button>
  // Liens Modifier et Supprimer d'une ligne, réservés à la logistique.
  const modifierSupprimer = (f: Fenetre, url: string, objet: string) =>
    gerer && (
      <>
        <button className="lien" onClick={() => setFenetre(f)}>
          Modifier
        </button>
        <button
          className="lien"
          onClick={() => setFenetre({ nom: 'suppression', url, message: `Supprimer définitivement ${objet} ?` })}
        >
          Supprimer
        </button>
      </>
    )

  const horsService = v.statut === 'HORS_SERVICE'
  // Le directeur dont dépend la logistique décide aussi ; un ancien serveur ne le dit pas.
  const statut = (v.changeStatut ?? gerer) && (v.statut === 'EN_SERVICE' || horsService) && (
    <button className="secondaire" onClick={() => setFenetre({ nom: horsService ? 'enService' : 'horsService' })}>
      {horsService ? 'Remettre en service' : 'Mettre hors service'}
    </button>
  )
  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/vehicules/parc">Parc de véhicules</Link>
        <span>{v.immatriculation}</span>
      </nav>
      <EnteteFiche
        icone="vehicule"
        teinte={TEINTE_STATUT[v.statut]}
        surtitre={LIBELLES_TYPE[v.type]}
        titre={v.immatriculation}
        sousTitre={`${v.marque} ${v.modele}${v.annee ? ` (${v.annee})` : ''}`}
        pastilles={
          <>
            <span className="pastille">
              <span className="point" aria-hidden="true" />
              {LIBELLES_STATUT[v.statut]}
            </span>
            {enMission && <span className="pastille">En mission : {enMission.destination}</span>}
          </>
        }
        actions={
          !gerer ? (
            statut
          ) : (
            <>
              <button className="secondaire" onClick={() => setFenetre({ nom: 'modifier' })}>
                Modifier
              </button>
              <button className="secondaire" onClick={() => setFenetre({ nom: 'releve' })}>
                Relever le compteur
              </button>
              <button className="secondaire" onClick={() => setFenetre({ nom: 'entretien' })}>
                Entretien
              </button>
              {v.affectation ? (
                <button className="secondaire" onClick={() => setFenetre({ nom: 'restituer' })}>
                  Enregistrer la restitution
                </button>
              ) : (
                <button className="secondaire" onClick={() => setFenetre({ nom: 'affecter' })}>
                  Affecter
                </button>
              )}
              {statut}
              <button className="secondaire" onClick={() => setFenetre({ nom: 'reformer' })}>
                Réformer
              </button>
            </>
          )
        }
        tuiles={
          <>
            <Tuile libelle="Compteur" icone="horloge" teinte="sarcelle">
              {km(v.kilometrage)}
            </Tuile>
            <Tuile libelle="Affecté à" icone="personne" teinte="bleu">
              {v.affectation?.beneficiaire ?? <span className="non-renseigne">Personne</span>}
            </Tuile>
            <Tuile libelle="Prochain entretien" icone="outil" teinte={prochain && prochain.etat !== 'A_VENIR' ? 'brique' : 'ambre'}>
              {prochain ? (
                [prochain.date && dateFr(prochain.date), prochain.kilometrage != null && km(prochain.kilometrage)].filter(Boolean).join(' ou ')
              ) : (
                <span className="non-renseigne">Non fixé</span>
              )}
            </Tuile>
            <Tuile libelle="Assurance" icone="bouclier" teinte={assurance?.etat === 'A_VENIR' ? 'vert' : 'brique'}>
              {assurance ? `Jusqu'au ${dateFr(assurance.date)}` : <span className="non-renseigne">Non enregistrée</span>}
            </Tuile>
          </>
        }
      />
      {erreurAction && (
        <p className="alerte alerte-erreur" role="alert">
          {erreurAction}
        </p>
      )}

      {v.horsService && (
        <p className="alerte alerte-info">
          Hors service depuis le {dateFr(v.horsService.date)}
          {v.horsService.parLeDirecteur && ', décidé par le directeur'}. Motif : {v.horsService.motif}
        </p>
      )}

      <nav className="onglets" role="tablist" aria-label="Rubriques du véhicule">
        {onglets.map((o) => (
          <button
            key={o.cle}
            type="button"
            role="tab"
            aria-selected={onglet === o.cle}
            className={`onglet teinte-${o.teinte}${onglet === o.cle ? ' onglet-actif' : ''}`}
            onClick={() => setOnglet(o.cle)}
          >
            <Icone nom={o.icone} taille={18} />
            {o.libelle}
            {!!o.compte && <span className="onglet-compte">{o.compte}</span>}
          </button>
        ))}
      </nav>

      <div role="tabpanel" className="panneau-onglet">
        {onglet === 'fiche' && (
          <div className="grille-cartes">
            {alertes.length > 0 && (
              <CarteFiche titre="À prévoir" icone="alerte" teinte="brique" libre className="pleine">
                <ul className="tdb-liste">
                  {alertes.map((e) => (
                    <li key={`${e.nature}-${e.objetId}`}>
                      {e.libelle} <span className="discret">– {quand(e)}</span> <PastilleEtat etat={e.etat} />
                    </li>
                  ))}
                </ul>
              </CarteFiche>
            )}
            <PhotoVehicule vehicule={v} onChange={recharger} />
            <CarteFiche titre="Identification" icone="etiquette" teinte="bleu">
              <Ligne libelle="Plaque">{v.plaqueEnAttente ? 'Pas encore reçue' : v.immatriculation}</Ligne>
              <Ligne libelle="Marque et modèle">{`${v.marque} ${v.modele}`}</Ligne>
              <Ligne libelle="Année">{v.annee}</Ligne>
              <Ligne libelle="Couleur">{v.couleur}</Ligne>
              <Ligne libelle="Numéro de châssis">{v.numeroChassis && <code>{v.numeroChassis}</code>}</Ligne>
              <Ligne libelle="Numéro de moteur">{v.numeroMoteur && <code>{v.numeroMoteur}</code>}</Ligne>
            </CarteFiche>
            <CarteFiche titre="Utilisation" icone="vehicule" teinte="sarcelle">
              <Ligne libelle="Type">{LIBELLES_TYPE[v.type]}</Ligne>
              <Ligne libelle="Carburant">{LIBELLES_CARBURANT[v.carburant]}</Ligne>
              <Ligne libelle="Places">{v.places}</Ligne>
              <Ligne libelle="Observations">{v.observations}</Ligne>
            </CarteFiche>
            {v.reception && (
              <CarteFiche titre="Réception à l'ARCA" icone="entree" teinte="ambre">
                <Ligne libelle="Arrivé par">{v.reception.mode && LIBELLES_ACQUISITION[v.reception.mode]}</Ligne>
                <Ligne libelle="Reçu le">{dateFr(v.reception.date)}</Ligne>
                <Ligne libelle="Compteur à la réception">{km(v.reception.kilometrage)}</Ligne>
                <Ligne libelle="État">{v.reception.etat && LIBELLES_ETAT_RECEPTION[v.reception.etat]}</Ligne>
                <Ligne libelle="Reçu par">{v.reception.recuPar}</Ligne>
                <Ligne libelle="Papiers">
                  {(v.reception.fichiers.length > 0 || v.reception.modifiable) && (
                    <button className="lien" onClick={() => setFenetre({ nom: 'reception' })}>
                      {v.reception.fichiers.length > 0 ? `Voir (${v.reception.fichiers.length})` : 'Ajouter le procès-verbal ou le bon de livraison'}
                    </button>
                  )}
                </Ligne>
              </CarteFiche>
            )}
            <CarteFiche titre="Acquisition" icone="argent" teinte="vert">
              <Ligne libelle="Date">{dateFr(v.dateAcquisition)}</Ligne>
              <Ligne libelle="Fournisseur">{v.fournisseur}</Ligne>
              <Ligne libelle="Valeur">{htg(v.valeurAcquisition)}</Ligne>
              {v.dateReforme && (
                <Ligne libelle="Réforme">
                  {`${dateFr(v.dateReforme)}, décision ${v.decisionReforme}${v.motifReforme ? ` : ${v.motifReforme}` : ''}`}
                </Ligne>
              )}
            </CarteFiche>
          </div>
        )}

        {onglet === 'missions' && (
          <>
            <Tableau colonnes={['Destination', 'Départ', 'Retour', 'Chauffeur', 'Distance', 'État']} vide="Aucune mission.">
              {v.missions.map((m) => (
                <tr key={m.id}>
                  <td>
                    <Link to={`/vehicules/demandes/${m.id}`}>{m.destination}</Link>
                    <div className="discret">{m.direction}</div>
                  </td>
                  <td>{dateHeure(m.depart)}</td>
                  <td>{dateHeure(m.retourEffectif ?? m.retour)}</td>
                  <td>{m.conducteur}</td>
                  <td>{m.kilometrageRetour != null && m.kilometrageDepart != null && km(m.kilometrageRetour - m.kilometrageDepart)}</td>
                  <td>
                    <PastilleDemande statut={m.statut} />
                    {m.probleme && <div className="discret">{m.probleme}</div>}
                  </td>
                </tr>
              ))}
            </Tableau>
            <ControlesDuVehicule vehiculeId={v.id} />
          </>
        )}

        {onglet === 'affectations' && (
          <Tableau colonnes={['Bénéficiaire', 'Du', 'Au', 'Observations']} vide="Ce véhicule n'a jamais été affecté.">
            {v.affectations.map((a) => (
              <tr key={a.id}>
                <td>{a.beneficiaire}</td>
                <td>{dateFr(a.dateDebut)}</td>
                <td>{a.dateFin ? dateFr(a.dateFin) : <span className="pastille pastille-verte">En cours</span>}</td>
                <td>{[a.observations, a.observationsFin].filter(Boolean).join(' / ')}</td>
              </tr>
            ))}
          </Tableau>
        )}

        {onglet === 'entretiens' && (
          <>
            <div className="barre-onglet">
              {ajouter('Nouvel entretien', { nom: 'entretien' })}
              {gerer && (
                <>
                  <button className="secondaire" onClick={() => setFenetre({ nom: 'reparation' })}>
                    Demander une réparation
                  </button>
                  <button className="secondaire" onClick={() => setFenetre({ nom: 'signaler' })}>
                    Signaler un problème
                  </button>
                  {v.intervalles && (
                    <button className="secondaire" onClick={() => setFenetre({ nom: 'frequences' })}>
                      Régler la fréquence
                    </button>
                  )}
                </>
              )}
            </div>
            {v.intervalles && (
              <p className="aide">
                {v.intervalles
                  .filter((i) => i.kilometres != null || i.mois != null)
                  .map(
                    (i) =>
                      `${LIBELLES_OPERATION[i.operation]} : ${[km(i.kilometres), i.mois != null && `${i.mois} mois`].filter(Boolean).join(' ou ')}${i.propre ? ' (propre à ce véhicule)' : ''}`,
                  )
                  .join('. ')}
                . La première échéance atteinte compte.
              </p>
            )}
            {!!v.signalements?.length && (
              <>
                <h2>Problèmes signalés</h2>
                <Tableau colonnes={['Problème', 'Signalé', 'Suite', '']} vide="">
                  {v.signalements.map((s) => (
                    <tr key={s.id}>
                      <td>
                        {LIBELLES_SIGNALEMENT[s.type]}
                        <div className="discret">{s.description}</div>
                      </td>
                      <td>
                        {dateFr(s.date)}
                        <div className="discret">{s.auteur}</div>
                      </td>
                      <td>
                        {s.traiteLe ? (
                          <>
                            {s.suite}
                            <div className="discret">{dateFr(s.traiteLe)}</div>
                          </>
                        ) : (
                          <span className="pastille pastille-brique">À traiter</span>
                        )}
                      </td>
                      <td>
                        {gerer && !s.traiteLe && (
                          <>
                            <button className="lien" onClick={() => setFenetre({ nom: 'reparation', objet: s })}>
                              Demander une réparation
                            </button>
                            <button className="lien" onClick={() => setFenetre({ nom: 'traiter', objet: s })}>
                              Marquer comme traité
                            </button>
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                </Tableau>
                <h2>Entretiens</h2>
              </>
            )}
            <Tableau colonnes={['Entretien', 'Dates', 'Garage', 'Coût', 'Prochain', 'État', '']} vide="Aucun entretien.">
              {v.entretiens.map((e) => (
                <tr key={e.id}>
                  <td>
                    {LIBELLES_ENTRETIEN[e.type]}
                    <div className="discret">{e.travaux}</div>
                    {e.reparationId && <Link to={`/vehicules/reparations/${e.reparationId}`}>Demande n° {e.reparationId}</Link>}
                  </td>
                  <td>
                    {dateFr(e.dateDebut)}
                    {(e.dateFin ?? e.dateFinPrevue) && ` au ${dateFr(e.dateFin ?? e.dateFinPrevue)}`}
                    {e.kilometrage != null && <div className="discret">{km(e.kilometrage)}</div>}
                  </td>
                  <td>{e.garage}</td>
                  <td>{htg(e.cout)}</td>
                  <td>{[km(e.prochainKilometrage), dateFr(e.prochaineDate)].filter(Boolean).join(' ou ')}</td>
                  <td>
                    <span className={`pastille pastille-${e.statut === 'TERMINE' ? 'grise' : e.statut === 'EN_COURS' ? 'ambre' : 'bleue'}`}>
                      {LIBELLES_STATUT_ENTRETIEN[e.statut]}
                    </span>
                  </td>
                  <td>
                    <button className="lien" onClick={() => setFenetre({ nom: 'piecesStock', objet: e })}>
                      Pièces
                    </button>
                    {gerer && e.statut === 'PLANIFIE' && (
                      <button className="lien" onClick={() => agir(`/api/vehicules/entretiens/${e.id}/debut`)}>
                        Entré au garage
                      </button>
                    )}
                    {gerer && e.statut === 'EN_COURS' && !e.reparationId && (
                      <>
                        <button className="lien" onClick={() => setFenetre({ nom: 'fin', objet: e })}>
                          Terminer
                        </button>
                        <button className="lien" onClick={() => setFenetre({ nom: 'entretien', objet: e })}>
                          Modifier
                        </button>
                      </>
                    )}
                    {e.statut === 'PLANIFIE' &&
                      modifierSupprimer({ nom: 'entretien', objet: e }, `/api/vehicules/entretiens/${e.id}`, "l'entretien prévu")}
                  </td>
                </tr>
              ))}
            </Tableau>
          </>
        )}

        {onglet === 'incidents' && (
          <IncidentsDuVehicule
            vehicule={{ id: v.id, libelle: `${v.immatriculation} · ${v.marque} ${v.modele}` }}
            gerer={gerer}
            reforme={v.statut === 'REFORME'}
            onChange={recharger}
          />
        )}

        {onglet === 'pieces' && (
          <>
            <div className="barre-onglet">{ajouter('Noter une pièce changée', { nom: 'remplacement' })}</div>
            <Tableau colonnes={['Pièce', 'Changée le', 'Référence', 'Fournisseur', 'Coût', 'Prochain', '']} vide="Aucune pièce changée.">
              {v.remplacements.map((r) => (
                <tr key={r.id}>
                  <td>
                    {r.libelle}
                    {r.quantite > 1 && ` × ${r.quantite}`}
                  </td>
                  <td>
                    {dateFr(r.date)}
                    {r.kilometrage != null && <div className="discret">{km(r.kilometrage)}</div>}
                  </td>
                  <td>{r.reference}</td>
                  <td>{r.fournisseur}</td>
                  <td>{htg(r.cout)}</td>
                  <td>{[km(r.prochainKilometrage), dateFr(r.prochaineDate)].filter(Boolean).join(' ou ')}</td>
                  <td>{modifierSupprimer({ nom: 'remplacement', objet: r }, `/api/vehicules/remplacements/${r.id}`, 'ce remplacement')}</td>
                </tr>
              ))}
            </Tableau>
          </>
        )}

        {onglet === 'documents' && (
          <>
            <div className="barre-onglet">{ajouter('Ajouter un papier', { nom: 'document' })}</div>
            <TuilesPapiers vehicule={v} />
            <Tableau colonnes={['Papier', 'Numéro', 'Organisme', 'Du', "Jusqu'au", 'Montant', ...(avecScans ? ['Scan'] : []), '']} vide="Aucun papier enregistré.">
              {v.documents.map((d) => (
                <tr key={d.id}>
                  <td>
                    {LIBELLES_DOCUMENT[d.type]}
                    {d.observations && <div className="discret">{d.observations}</div>}
                  </td>
                  <td>{d.numero}</td>
                  <td>{d.organisme}</td>
                  <td>{dateFr(d.dateDebut)}</td>
                  <td>{dateFr(d.dateEcheance)}</td>
                  <td>{htg(d.montant)}</td>
                  {avecScans && (
                    <td>
                      {d.scans?.length || gerer ? (
                        <button className="lien" onClick={() => setFenetre({ nom: 'scans', id: d.id })}>
                          {d.scans?.length ? `Voir (${d.scans.length})` : 'Scanner'}
                        </button>
                      ) : (
                        <span className="non-renseigne">Aucun</span>
                      )}
                    </td>
                  )}
                  <td>{modifierSupprimer({ nom: 'document', objet: d }, `/api/vehicules/documents/${d.id}`, 'ce papier')}</td>
                </tr>
              ))}
            </Tableau>
          </>
        )}

        {onglet === 'carburant' && <BonsDuVehicule vehiculeId={v.id} />}

        {onglet === 'cout' && <CoutsDuVehicule vehiculeId={v.id} />}

        {onglet === 'compteur' && (
          <>
            <div className="barre-onglet">
              {ajouter('Relever le compteur', { nom: 'releve' })}
              {gerer && (
                <button className="secondaire" onClick={() => setFenetre({ nom: 'correction' })}>
                  Corriger une erreur
                </button>
              )}
            </div>
            <Tableau colonnes={['Date', 'Kilométrage', 'Origine', 'Saisi par']} vide="Aucun relevé.">
              {v.releves.map((r) => (
                <tr key={r.id}>
                  <td>{dateFr(r.date)}</td>
                  <td>{km(r.kilometrage)}</td>
                  <td>
                    {LIBELLES_ORIGINE[r.origine] ?? r.origine}
                    {r.motif && <div className="discret">{r.motif}</div>}
                  </td>
                  <td>{r.auteur}</td>
                </tr>
              ))}
            </Tableau>
          </>
        )}
      </div>

      {fenetre?.nom === 'modifier' && <FormulaireVehicule vehicule={v} onFermer={fermer} onEnregistre={fait} />}
      {fenetre?.nom === 'affecter' && <DialogueAffectation vehicule={v} {...suite} />}
      {fenetre?.nom === 'restituer' && <DialogueRestitution vehicule={v} {...suite} />}
      {fenetre?.nom === 'reformer' && <DialogueReforme vehicule={v} {...suite} />}
      {(fenetre?.nom === 'releve' || fenetre?.nom === 'correction') && (
        <DialogueReleve
          vehiculeId={v.id}
          libelle={v.immatriculation}
          kilometrage={v.kilometrage}
          correction={fenetre.nom === 'correction'}
          {...suite}
        />
      )}
      {fenetre?.nom === 'horsService' && <DialogueHorsService vehicule={v} {...suite} />}
      {fenetre?.nom === 'enService' && (
        <DialogueConfirmation
          titre="Remettre en service"
          message={`${v.immatriculation} pourra de nouveau partir en mission et recevoir des bons.`}
          bouton="Remettre en service"
          url={`/api/vehicules/parc/${v.id}/statut`}
          corps={{ statut: 'EN_SERVICE' }}
          {...suite}
        />
      )}
      {fenetre?.nom === 'entretien' && <DialogueEntretien vehicule={v} entretien={fenetre.objet} {...suite} />}
      {fenetre?.nom === 'frequences' && <DialogueFrequences vehicule={v} {...suite} />}
      {fenetre?.nom === 'signaler' && (
        <DialogueSignalement vehicules={[{ id: v.id, libelle: `${v.immatriculation} · ${v.marque} ${v.modele}` }]} {...suite} />
      )}
      {fenetre?.nom === 'reparation' && (
        <DialogueDemandeReparation
          vehicules={[{ id: v.id, libelle: `${v.immatriculation} · ${v.marque} ${v.modele}` }]}
          signalementId={fenetre.objet?.id}
          probleme={fenetre.objet?.description}
          onFermer={fermer}
        />
      )}
      {fenetre?.nom === 'traiter' && <DialogueTraitement signalement={fenetre.objet} {...suite} />}
      {fenetre?.nom === 'fin' && <DialogueFinEntretien vehicule={v} entretien={fenetre.objet} {...suite} />}
      {fenetre?.nom === 'piecesStock' && (
        <PiecesEntretien entretien={fenetre.objet} gerer={gerer && fenetre.objet.statut !== 'TERMINE'} onFermer={fermer} />
      )}
      {fenetre?.nom === 'remplacement' && <DialogueRemplacement vehicule={v} remplacement={fenetre.objet} {...suite} />}
      {fenetre?.nom === 'document' && <DialogueDocument vehicule={v} document={fenetre.objet} {...suite} />}
      {fenetre?.nom === 'reception' && v.reception && (
        <Dialogue titre={`Papiers de la réception de ${v.immatriculation}`} onFermer={fermer}>
          <FichiersJoints
            url={`/api/vehicules/parc/${v.id}/reception/fichiers`}
            fichiers={v.reception.fichiers}
            vide="Aucun papier."
            ajouter={v.reception.modifiable ? 'Ajouter le procès-verbal ou le bon de livraison' : undefined}
            retirer={v.reception.modifiable}
            onChange={recharger}
          />
        </Dialogue>
      )}
      {papierOuvert && (
        <Dialogue titre={`Scan : ${LIBELLES_DOCUMENT[papierOuvert.type]} jusqu'au ${dateFr(papierOuvert.dateEcheance)}`} onFermer={fermer}>
          <FichiersJoints
            url={`/api/vehicules/documents/${papierOuvert.id}/scans`}
            fichiers={papierOuvert.scans ?? []}
            vide="Aucun scan."
            ajouter={gerer ? 'Ajouter un scan ou une photo' : undefined}
            retirer={gerer}
            onChange={recharger}
          />
        </Dialogue>
      )}
      {fenetre?.nom === 'suppression' && (
        <DialogueConfirmation
          titre="Confirmer la suppression"
          message={fenetre.message}
          bouton="Supprimer"
          url={fenetre.url}
          suppression
          {...suite}
        />
      )}
    </section>
  )
}

/** Les quatre papiers suivis, avec la date d'expiration de celui qui est en vigueur. */
function TuilesPapiers({ vehicule: v }: { vehicule: FicheVehicule }) {
  return (
    <dl className="tuiles-conge">
      {(['ASSURANCE', 'VIGNETTE', 'IMMATRICULATION', 'VITRES_TEINTEES'] as const).map((type) => {
        const echeance = v.echeances.find((e) => e.nature === 'DOCUMENT' && v.documents.some((d) => d.id === e.objetId && d.type === type))
        const facultatif = type === 'VITRES_TEINTEES'
        return (
          <Tuile
            key={type}
            libelle={LIBELLES_DOCUMENT[type]}
            icone={type === 'ASSURANCE' ? 'bouclier' : 'document'}
            teinte={echeance ? (echeance.etat === 'A_VENIR' ? 'vert' : echeance.etat === 'PROCHE' ? 'ambre' : 'brique') : facultatif ? 'bleu' : 'brique'}
          >
            {!echeance ? (
              <span className="non-renseigne">{facultatif ? 'Si vitres teintées' : 'Non enregistrée'}</span>
            ) : (
              `${echeance.etat === 'DEPASSEE' ? 'Expirée le' : "Jusqu'au"} ${dateFr(echeance.date)}`
            )}
          </Tuile>
        )
      })}
    </dl>
  )
}
