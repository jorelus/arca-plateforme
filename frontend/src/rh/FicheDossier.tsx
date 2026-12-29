import { useState, type ReactNode } from 'react'
import ChoixPhoto from '../composants/ChoixPhoto.tsx'
import { CarteFiche as Carte, Ligne, type Teinte } from '../composants/Fiche.tsx'
import Icone, { type NomIcone } from '../composants/Icone.tsx'
import { dateFr, dateHeureFr, useDonnees } from '../composants/outils.ts'
import EvenementsCarriere from './EvenementsCarriere.tsx'
import OngletDiscipline from './OngletDiscipline.tsx'
import SignatureAgent from './SignatureAgent.tsx'
import RubriqueFamille from './RubriqueFamille.tsx'
import RubriqueFormations from './RubriqueFormations.tsx'
import RubriquePrets from './RubriquePrets.tsx'
import RubriqueProtection from './RubriqueProtection.tsx'
import type { CarriereVue, DroitsDossier } from './familleCarriere.ts'
import { CarteRemuneration } from './Remuneration.tsx'
import { ancienneteTexte, tailleTexte } from './outils.ts'
import {
  LIBELLES_CATEGORIE_PIECE,
  LIBELLES_MOTIF_DEPART,
  LIBELLES_ETAT_CIVIL,
  LIBELLES_MODE_PAIEMENT,
  LIBELLES_NIVEAU_ETUDE,
  LIBELLES_STATUT_AGENT,
  LIBELLES_STATUT_EMPLOI,
  type CategoriePiece,
  type DossierVue,
  type PeriodeVue,
  type PieceVue,
  type Solde,
} from './types.ts'

type Onglet = 'identite' | 'carriere' | 'paie' | 'formation' | 'conges' | 'discipline' | 'pieces'

/**
 * Dossier d'un agent en lecture : en-tête (photo, nom, poste, matricule, situation), puis un onglet par
 * sujet (Orelus, 22 déc.). Chaque information n'est affichée qu'à un endroit. « Modifier le dossier » est
 * proposé dans chaque onglet qui montre des champs de la fiche. Les actions sont passées par la page.
 */
export default function FicheDossier({
  dossier,
  actionsEntete,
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
  droits,
  onDossierModifie = () => {},
  onDemande = () => {},
}: {
  dossier: DossierVue
  /** Boutons de l'en-tête (badge, compte, départ…). */
  actionsEntete?: ReactNode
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
  /** Droits sur la famille et les événements de carrière ; absent : lecture seule. */
  droits?: DroitsDossier
  onDossierModifie?: () => void
  onDemande?: () => void
}) {
  const a = dossier.agent
  const [onglet, setOnglet] = useState<Onglet>('identite')
  const [nature, setNature] = useState<CategoriePiece | ''>('')
  const { donnees: soldes } = useDonnees<Solde[]>(`/api/rh/agents/${a.id}/soldes?v=${versionSoldes}`)
  const { donnees: pieces, erreur: erreurPieces } = useDonnees<PieceVue[]>(`/api/rh/agents/${a.id}/pieces?v=${versionPieces}`)

  const { donnees: carriere, recharger: rechargerCarriere } = useDonnees<CarriereVue>(`/api/rh/agents/${a.id}/carriere`)

  const onglets: { cle: Onglet; libelle: string; icone: NomIcone; teinte: Teinte; compte?: number }[] = [
    { cle: 'identite', libelle: 'Identité et famille', icone: 'personne', teinte: 'bleu' },
    {
      cle: 'carriere',
      libelle: 'Carrière',
      icone: 'frise',
      teinte: 'sarcelle',
      compte: dossier.periodes.length + (carriere?.evenements.length ?? 0),
    },
    { cle: 'paie', libelle: 'Paie et retraite', icone: 'argent', teinte: 'violet' },
    { cle: 'formation', libelle: 'Formation', icone: 'diplome', teinte: 'ambre' },
    { cle: 'conges', libelle: 'Congés', icone: 'calendrier', teinte: 'vert' },
    { cle: 'discipline', libelle: 'Discipline', icone: 'alerte', teinte: 'brique' },
    { cle: 'pieces', libelle: 'Pièces', icone: 'dossier', teinte: 'bleu', compte: pieces?.length },
  ]
  const restantAnnuel = soldes?.find((x) => x.exercice === Math.max(...soldes.map((y) => y.exercice)))?.restant
  const naissance = [
    dateFr(a.dateNaissance),
    a.communeNaissance
      ? `à ${a.communeNaissance.libelle} (${a.communeNaissance.departementLibelle})`
      : a.lieuNaissance
        ? `à ${a.lieuNaissance}`
        : '',
  ]
    .filter(Boolean)
    .join(' ')

  return (
    <>
      <header className={`profil-agent profil-${a.statut.toLowerCase()}`}>
        <div className="profil-banniere" aria-hidden="true" />
        <div className="profil-corps">
          <div className="profil-photo">
            <ChoixPhoto
              id={a.id}
              prenom={a.prenom}
              nom={a.nom}
              version={a.photoVersion}
              url={`/api/rh/agents/${a.id}/photo`}
              image={`/api/rh/agents/${a.id}/photo`}
              modifiable={photoModifiable}
              onModifiee={onPhotoModifiee}
              aide=""
            />
          </div>
          <div className="profil-identite">
            <div className="profil-pastilles">
              {/* Détaché ou en disponibilité : l'agent n'est plus « en activité » (décret de 2005, art. 102). */}
              {!(carriere?.position && a.statut === 'ACTIF') && (
                <span className={`pastille pastille-statut-${a.statut.toLowerCase()}`}>
                  <span className="point" aria-hidden="true" />
                  {LIBELLES_STATUT_AGENT[a.statut]}
                </span>
              )}
              <span className="pastille pastille-emploi">{LIBELLES_STATUT_EMPLOI[a.statutEmploi]}</span>
              {carriere?.position && (
                <span className="pastille pastille-attente">
                  {carriere.position.type === 'DETACHEMENT' ? 'En détachement' : 'En disponibilité'}
                  {carriere.position.jusquau &&
                    (carriere.position.echue
                      ? `, échéance passée le ${dateFr(carriere.position.jusquau)}`
                      : ` jusqu'au ${dateFr(carriere.position.jusquau)}`)}
                </span>
              )}
            </div>
            <h2 className="profil-nom">
              {a.prenom} <span className="profil-nom-famille">{a.nom}</span>
            </h2>
            <div className="profil-poste">
              <Icone nom="mallette" taille={16} />
              {a.poste || <span className="non-renseigne">Poste non renseigné</span>}
              {a.direction && <span className="discret"> · {a.direction}</span>}
            </div>
            <div className="profil-contacts">
              {a.telephone && (
                <a href={`tel:${a.telephone.replace(/\s/g, '')}`}>
                  <Icone nom="telephone" taille={16} /> {a.telephone}
                </a>
              )}
              {a.courriel && (
                <a href={`mailto:${a.courriel}`}>
                  <Icone nom="courriel" taille={16} /> {a.courriel}
                </a>
              )}
            </div>
          </div>
          {actionsEntete && <div className="profil-actions">{actionsEntete}</div>}
        </div>
        <dl className="profil-tuiles">
          <div className="tuile teinte-bleu">
            <span className="vignette"><Icone nom="matricule" /></span>
            <dt>Matricule</dt>
            <dd>{a.matricule}</dd>
          </div>
          <div className="tuile teinte-sarcelle">
            <span className="vignette"><Icone nom="entree" /></span>
            <dt>Entrée à l'ARCA</dt>
            <dd>{dateFr(a.dateEntree)}</dd>
          </div>
          <div className="tuile teinte-violet">
            <span className="vignette"><Icone nom="sablier" /></span>
            <dt>Ancienneté</dt>
            <dd>{ancienneteTexte(dossier.anciennete)}</dd>
          </div>
          <div className="tuile teinte-vert">
            <span className="vignette"><Icone nom="calendrier" /></span>
            <dt>Congé restant</dt>
            <dd>{restantAnnuel === undefined ? '—' : `${restantAnnuel} jour${restantAnnuel > 1 ? 's' : ''}`}</dd>
          </div>
          <div className="tuile teinte-ambre">
            <span className="vignette"><Icone nom="cle" /></span>
            <dt>Compte SIGA</dt>
            <dd>{a.compte ?? <span className="non-renseigne">Aucun</span>}</dd>
          </div>
        </dl>
      </header>

      {a.statut !== 'ACTIF' && (
        <p className="alerte alerte-attention">
          {LIBELLES_STATUT_AGENT[a.statut]}
          {a.dateDepart && ` : départ le ${dateFr(a.dateDepart)}`}
          {a.motifDepart && ` (${LIBELLES_MOTIF_DEPART[a.motifDepart].toLowerCase()})`}
          {a.departClotureLe && `. Dossier clos le ${dateHeureFr(a.departClotureLe)}.`}
        </p>
      )}

      <nav className="onglets" role="tablist" aria-label="Rubriques du dossier">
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
            {o.compte !== undefined && o.compte > 0 && <span className="onglet-compte">{o.compte}</span>}
          </button>
        ))}
      </nav>

      {onglet === 'identite' && (
        <div role="tabpanel" aria-label="Identité" className="panneau-onglet teinte-bleu">
          {actionsIdentite && <div className="barre-onglet">{actionsIdentite}</div>}
          <div className="grille-cartes">
            <Carte titre="État civil" icone="personne" teinte="bleu" sousTitre="Identité et pièces officielles">
              <Ligne libelle="Nom">{a.nom}</Ligne>
              <Ligne libelle="Prénom">{a.prenom}</Ligne>
              <Ligne libelle="Sexe">{a.sexe === 'F' ? 'Féminin' : a.sexe === 'M' ? 'Masculin' : null}</Ligne>
              <Ligne libelle="Naissance">{naissance}</Ligne>
              <Ligne libelle="État civil">{a.etatCivil && LIBELLES_ETAT_CIVIL[a.etatCivil]}</Ligne>
              <Ligne libelle="NIF">{a.nif && <code className="code-entite">{a.nif}</code>}</Ligne>
              <Ligne libelle="NINU">{a.ninu && <code className="code-entite">{a.ninu}</code>}</Ligne>
            </Carte>
            <Carte titre="Coordonnées" icone="telephone" teinte="vert" sousTitre="Joindre l'agent, ou qui prévenir">
              <Ligne libelle="Téléphone">{a.telephone}</Ligne>
              <Ligne libelle="Courriel">{a.courriel}</Ligne>
              <Ligne libelle="Adresse">{a.adresse}</Ligne>
              <Ligne libelle="En cas d'urgence">
                {[a.personneAPrevenir, a.telephoneUrgence].filter(Boolean).join(', ')}
              </Ligne>
            </Carte>
            <SignatureAgent agentId={a.id} droits={droits} />
          </div>
          <RubriqueFamille agentId={a.id} droits={droits} onDemande={onDemande} />
        </div>
      )}

      {onglet === 'carriere' && (
        <div role="tabpanel" aria-label="Carrière" className="panneau-onglet teinte-sarcelle">
          {actionsIdentite && <div className="barre-onglet">{actionsIdentite}</div>}
          <div className="grille-cartes">
            <Carte titre="Emploi actuel" icone="mallette" teinte="violet" sousTitre="Poste et affectation" className="pleine">
              <Ligne libelle="Poste">{a.poste}</Ligne>
              <Ligne libelle="Affectation">{a.direction}</Ligne>
              <Ligne libelle="Statut">
                {LIBELLES_STATUT_EMPLOI[a.statutEmploi]}
                {a.statutEmploi === 'CONSULTANT' &&
                  ` (congé du contrat : ${a.congeAnnuelContrat ?? 0} j par exercice)`}
              </Ligne>
              {a.statutEmploi === 'CONTRACTUEL' && (
                <Ligne libelle="Contrat signé le">{a.dateContrat ? dateFr(a.dateContrat) : null}</Ligne>
              )}
              {(a.statutEmploi === 'CONTRACTUEL' || a.statutEmploi === 'CONSULTANT') && (
                <Ligne libelle="Fin du contrat">{a.dateFinContrat ? dateFr(a.dateFinContrat) : null}</Ligne>
              )}
              <Ligne libelle="Entrée à l'ARCA">{dateFr(a.dateEntree)}</Ligne>
              <Ligne libelle="Ancienneté">{ancienneteTexte(dossier.anciennete)}</Ligne>
            </Carte>
          </div>
          {carriere && (
            <EvenementsCarriere
              agent={a}
              carriere={carriere}
              droits={droits}
              onChange={rechargerCarriere}
              onDossierModifie={onDossierModifie}
              onDemande={onDemande}
            />
          )}
          <div className="barre-onglet">
            <h3>Périodes de service</h3>
            {actionsCarriere}
          </div>
          {dossier.periodes.length === 0 ? (
            <div className="etat-vide">
              <strong>Aucune période saisie</strong>
              <span className="discret">L'ancienneté court depuis la date d'entrée ({dateFr(a.dateEntree)}).</span>
            </div>
          ) : (
            <ol className="frise">
              {dossier.periodes.map((p) => (
                <li key={p.id} className={p.dateFin ? '' : 'frise-en-cours'}>
                  <div className="frise-dates">
                    {dateFr(p.dateDebut)} → {p.dateFin ? dateFr(p.dateFin) : <strong>en cours</strong>}
                  </div>
                  <div className="frise-corps">
                    <strong>{p.poste || LIBELLES_STATUT_EMPLOI[p.statutEmploi]}</strong>
                    <span className="discret">
                      {[LIBELLES_STATUT_EMPLOI[p.statutEmploi], p.direction].filter(Boolean).join(' · ')}
                    </span>
                    {p.acte && <span className="discret">Acte : {p.acte}</span>}
                  </div>
                  {actionsPeriode && <div className="frise-actions">{actionsPeriode(p)}</div>}
                </li>
              ))}
            </ol>
          )}
        </div>
      )}

      {onglet === 'paie' && (
        <div role="tabpanel" aria-label="Paie et retraite" className="panneau-onglet teinte-violet">
          {actionsIdentite && <div className="barre-onglet">{actionsIdentite}</div>}
          <div className="grille-cartes">
            <CarteRemuneration agent={a} masquee={dossier.remunerationMasquee ?? false} />
            <Carte titre="Paiement du salaire" icone="banque" teinte="ambre" sousTitre="Chèque ou virement bancaire">
              <Ligne libelle="Mode">{a.modePaiement && LIBELLES_MODE_PAIEMENT[a.modePaiement]}</Ligne>
              <Ligne libelle="Banque">{a.banque}</Ligne>
              <Ligne libelle="N° de compte">{a.numeroCompte && <code className="code-entite">{a.numeroCompte}</code>}</Ligne>
            </Carte>
          </div>
          <RubriquePrets agentId={a.id} droits={droits} onDemande={onDemande} />
          <RubriqueProtection
            agentId={a.id}
            etatCivil={a.etatCivil}
            pieces={pieces ?? null}
            droits={droits}
            onDemande={onDemande}
          />
        </div>
      )}

      {onglet === 'formation' && (
        <div role="tabpanel" aria-label="Formation" className="panneau-onglet teinte-ambre">
          {actionsIdentite && <div className="barre-onglet">{actionsIdentite}</div>}
          <div className="grille-cartes">
            <Carte titre="Études" icone="diplome" teinte="ambre" sousTitre="Niveau et diplôme" className="pleine">
              <Ligne libelle="Niveau d'étude">{a.niveauEtude && LIBELLES_NIVEAU_ETUDE[a.niveauEtude]}</Ligne>
              <Ligne libelle="Diplôme">{a.diplome}</Ligne>
            </Carte>
          </div>
          <RubriqueFormations agentId={a.id} droits={droits} onDemande={onDemande} />
        </div>
      )}

      {onglet === 'discipline' && (
        <OngletDiscipline agent={a} carriere={carriere} droits={droits} onDemande={onDemande} />
      )}

      {onglet === 'conges' && (
        <div role="tabpanel" aria-label="Congés" className="panneau-onglet teinte-vert">
          {actionsSoldes && <div className="barre-onglet">{actionsSoldes}</div>}
          {soldes && soldes.length === 0 && <p className="discret">Aucun type de congé décompté.</p>}
          {soldes && soldes.length > 0 && (
            <div className="grille-cartes">
              {soldes.map((s) => {
                const total = Math.max(1, s.acquis + s.report)
                return (
                  <section key={`${s.typeId}-${s.exercice}`} className="carte-fiche carte-solde teinte-vert">
                    <header>
                      <span className="vignette">
                        <Icone nom="calendrier" />
                      </span>
                      <div>
                        <h3>{s.type}</h3>
                        <span className="discret petit">Exercice {s.libelleExercice}</span>
                      </div>
                    </header>
                    <div className="solde-restant">
                      <span className="recap-valeur">{s.restant}</span>
                      <span className="discret">jour{s.restant > 1 ? 's' : ''} restant{s.restant > 1 ? 's' : ''}</span>
                    </div>
                    <div className="jauge" aria-hidden="true">
                      <span className="jauge-pris" style={{ width: `${(100 * s.pris) / total}%` }} />
                      <span className="jauge-attente" style={{ width: `${(100 * s.enAttente) / total}%` }} />
                    </div>
                    <dl className="solde-details">
                      <dt>Acquis</dt>
                      <dd>{s.acquis}</dd>
                      <dt>Report</dt>
                      <dd>{s.report}</dd>
                      <dt>Pris</dt>
                      <dd>{s.pris}</dd>
                      <dt>En attente</dt>
                      <dd>{s.enAttente}</dd>
                    </dl>
                  </section>
                )
              })}
            </div>
          )}
        </div>
      )}

      {onglet === 'pieces' && (
        <div role="tabpanel" aria-label="Pièces" className="panneau-onglet teinte-brique">
          <div className="barre-onglet">
            {pieces && pieces.length > 0 && (
              <div className="puces-filtre" role="group" aria-label="Filtrer par nature">
                <button type="button" className={nature === '' ? 'puce puce-active' : 'puce'} onClick={() => setNature('')}>
                  Toutes ({pieces.length})
                </button>
                {(Object.keys(LIBELLES_CATEGORIE_PIECE) as CategoriePiece[])
                  .filter((c) => pieces.some((p) => p.categorie === c))
                  .map((c) => (
                    <button
                      key={c}
                      type="button"
                      className={nature === c ? 'puce puce-active' : 'puce'}
                      onClick={() => setNature(c)}
                    >
                      {LIBELLES_CATEGORIE_PIECE[c]} ({pieces.filter((p) => p.categorie === c).length})
                    </button>
                  ))}
              </div>
            )}
            {actionsPieces}
          </div>
          {erreurPieces && <p className="alerte alerte-erreur">{erreurPieces}</p>}
          {pieces && pieces.length === 0 && (
            <div className="etat-vide">
              <strong>Aucune pièce</strong>
              <span className="discret">Carte d'identité, acte de naissance, diplômes, lettres…</span>
            </div>
          )}
          {pieces && pieces.length > 0 && (
            <ul className="grille-pieces">
              {pieces
                .filter((p) => !nature || p.categorie === nature)
                .map((p) => (
                  <li key={p.id} className="carte-piece">
                    <span className={`icone-piece ${p.typeMime === 'application/pdf' ? 'icone-pdf' : 'icone-image'}`} aria-hidden="true">
                      {p.typeMime === 'application/pdf' ? 'PDF' : 'IMG'}
                    </span>
                    <div className="carte-piece-texte">
                      <a href={`/api/rh/agents/${a.id}/pieces/${p.id}/fichier`} target="_blank" rel="noreferrer">
                        {p.libelle}
                      </a>
                      <span className="discret">
                        {LIBELLES_CATEGORIE_PIECE[p.categorie]}
                        {(p.dateDocument || p.reference) &&
                          ` · ${[dateFr(p.dateDocument), p.reference].filter(Boolean).join(', ')}`}
                      </span>
                      <span className="discret petit">
                        {tailleTexte(p.taille)} · ajoutée le {dateHeureFr(p.ajouteeLe)}
                      </span>
                    </div>
                    {actionsPiece && <div className="carte-piece-actions">{actionsPiece(p)}</div>}
                  </li>
                ))}
            </ul>
          )}
        </div>
      )}
    </>
  )
}
