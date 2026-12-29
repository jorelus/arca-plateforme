import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client.ts'
import { CarteFiche, EnteteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import { dateFr, messageErreur, useDonnees } from '../composants/outils.ts'
import { DecisionSurPapier, DialogueDecisionPapier } from '../rh/DecisionPapier.tsx'
import { useAccesVehicules } from './acces.ts'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { DialogueDevis, DialogueGarage, DialogueModification, DialogueRetourGarage } from './DialoguesReparation.tsx'
import { FichiersJoints } from './FichiersJoints.tsx'
import { dateHeure, htg } from './formats.ts'
import { PastilleReparation } from './Pastilles.tsx'
import { LIBELLES_ETAPE_REPARATION, LIBELLES_STATUT, type FicheReparation, type StatutReparation } from './types.ts'

type Fenetre = 'modifier' | 'devis' | 'garage' | 'retour' | 'valider' | 'refuser' | 'annuler' | 'reviser' | 'papier'

/** Couleur de la fiche selon l'état de la demande. */
const TEINTE: Record<StatutReparation, Teinte> = {
  DEMANDEE: 'ambre',
  A_VALIDER_DAB: 'ambre',
  A_VALIDER_DG: 'ambre',
  VALIDEE: 'bleu',
  EN_REPARATION: 'bleu',
  TERMINEE: 'vert',
  REFUSEE: 'brique',
  ANNULEE: 'brique',
}

/** Fiche d'une demande de réparation : le problème, le devis, le garage, l'historique et les actions permises. */
export default function PageReparation() {
  const { id } = useParams()
  const { consulter } = useAccesVehicules()
  const { donnees: r, erreur, recharger } = useDonnees<FicheReparation>(`/api/vehicules/reparations/${id}`)
  const [fenetre, setFenetre] = useState<Fenetre | null>(null)
  const [erreurAction, setErreurAction] = useState<string | null>(null)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!r) return <p className="chargement">Chargement…</p>
  const url = `/api/vehicules/reparations/${r.id}`
  const a = r.actions
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      recharger()
    },
  }
  // Le DG se réserve la décision, ou la rend.
  const reserver = async (oui: boolean) => {
    setErreurAction(null)
    try {
      await (oui ? api.post(`${url}/reserve`) : api.supprimer(`${url}/reserve`))
      recharger()
    } catch (ex) {
      setErreurAction(messageErreur(ex))
    }
  }
  const bouton = (libelle: string, f: Fenetre, classe = 'secondaire') => (
    <button className={classe} onClick={() => setFenetre(f)}>
      {libelle}
    </button>
  )
  // Carte d'un genre de fichiers ; absente s'il n'y a rien à voir ni à ajouter.
  const fichiers = (titre: string, categorie: 'PHOTO' | 'DEVIS' | 'FACTURE', liste: FicheReparation['photos'], vide: string, ajouter: string) =>
    (liste.length > 0 || a.joindre.includes(categorie)) && (
      <CarteFiche titre={titre} icone="document" teinte="violet" libre>
        <FichiersJoints
          url={`${url}/fichiers`}
          urlAjout={`${url}/fichiers?categorie=${categorie}`}
          fichiers={liste}
          vide={vide}
          ajouter={a.joindre.includes(categorie) ? ajouter : undefined}
          retirer={a.joindre.includes(categorie)}
          onChange={recharger}
        />
      </CarteFiche>
    )
  const agit = Object.entries(a).some(([cle, v]) => cle !== 'joindre' && !!v)
  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/vehicules/reparations">Demandes de réparation</Link>
        <span>n° {r.id}</span>
      </nav>
      <EnteteFiche
        icone="outil"
        teinte={TEINTE[r.statut]}
        surtitre={`Demande de réparation n° ${r.id}`}
        titre={r.vehicule}
        sousTitre={`Demandée par ${r.demandeur}, le ${dateFr(r.date)}`}
        pastilles={
          <>
            <PastilleReparation statut={r.statut} />
            {r.reservee && r.statut === 'A_VALIDER_DG' && <span className="pastille">Réservée au DG</span>}
            {r.signeeParDelegation && <span className="pastille">Par délégation de signature du DG</span>}
          </>
        }
        actions={
          agit && (
            <>
              {a.valider && bouton('Accorder', 'valider', '')}
              {a.papier && bouton('Enregistrer la décision signée sur papier', 'papier', '')}
              {a.chiffrer && bouton(r.devis == null ? 'Enregistrer le devis' : 'Modifier le devis', 'devis', r.devis == null ? '' : 'secondaire')}
              {a.demarrer && bouton('Entrée au garage', 'garage', '')}
              {a.terminer && bouton('Retour du garage', 'retour', '')}
              {a.modifier && bouton('Modifier', 'modifier')}
              {a.refuser && bouton('Refuser', 'refuser')}
              {a.reviser && bouton('Revenir sur la décision du DGA', 'reviser')}
              {a.reserver && (
                <button className="secondaire" onClick={() => reserver(true)}>
                  Me réserver la décision
                </button>
              )}
              {a.leverReserve && (
                <button className="secondaire" onClick={() => reserver(false)}>
                  Laisser aussi le DGA signer
                </button>
              )}
              {a.annuler && bouton('Annuler la demande', 'annuler')}
            </>
          )
        }
        tuiles={
          <>
            <Tuile libelle="Garage" icone="outil" teinte="ambre">
              {r.garage ?? <span className="non-renseigne">Pas encore choisi</span>}
            </Tuile>
            <Tuile libelle="Devis" icone="argent" teinte="bleu">
              {r.devis == null ? <span className="non-renseigne">Pas encore reçu</span> : htg(r.devis)}
            </Tuile>
            <Tuile libelle="Coût réel" icone="argent" teinte="vert">
              {r.auGarage?.cout == null ? <span className="non-renseigne">Au retour du garage</span> : htg(r.auGarage.cout)}
            </Tuile>
            <Tuile libelle="État du véhicule" icone="vehicule" teinte="sarcelle">
              {LIBELLES_STATUT[r.statutVehicule]}
            </Tuile>
          </>
        }
      />
      {erreurAction && (
        <p className="alerte alerte-erreur" role="alert">
          {erreurAction}
        </p>
      )}
      <div className="grille-cartes">
        <CarteFiche titre="Demande" icone="alerte" teinte="brique">
          <Ligne libelle="Problème">{r.probleme}</Ligne>
          <Ligne libelle="Le véhicule peut rouler">{r.immobilise ? 'Non' : 'Oui'}</Ligne>
          {r.papier && (
            <Ligne libelle="Décision">
              <DecisionSurPapier papier={r.papier} url={url} />
            </Ligne>
          )}
          {consulter && (
            <Ligne libelle="Véhicule">
              <Link to={`/vehicules/parc/${r.vehiculeId}`}>Ouvrir sa fiche</Link>
            </Ligne>
          )}
        </CarteFiche>
        {r.travaux && (
          <CarteFiche titre="Réparation" icone="outil" teinte="ambre">
            <Ligne libelle={r.auGarage?.sortie ? 'Travaux faits' : 'Travaux à faire'}>{r.auGarage?.sortie ? r.auGarage.travaux : r.travaux}</Ligne>
            {r.auGarage && <Ligne libelle="Entré au garage le">{dateFr(r.auGarage.entree)}</Ligne>}
            {r.auGarage?.sortie ? (
              <Ligne libelle="Sorti le">{dateFr(r.auGarage.sortie)}</Ligne>
            ) : (
              r.auGarage?.sortiePrevue && <Ligne libelle="Sortie prévue le">{dateFr(r.auGarage.sortiePrevue)}</Ligne>
            )}
          </CarteFiche>
        )}
        {fichiers('Photos', 'PHOTO', r.photos, 'Aucune photo.', 'Ajouter des photos')}
        {fichiers('Devis du garage', 'DEVIS', r.scansDevis, 'Aucun scan.', 'Ajouter le devis')}
        {fichiers('Facture', 'FACTURE', r.factures, 'Aucun scan.', 'Ajouter la facture')}
        <CarteFiche titre="Historique" icone="frise" teinte="bleu" libre>
          <ol className="tdb-liste">
            {r.etapes.map((e, i) => (
              <li key={i}>
                <strong>{LIBELLES_ETAPE_REPARATION[e.nature] ?? e.nature}</strong> par {e.auteur}, le {dateHeure(e.date)}
                {e.commentaire && <div className="discret">{e.commentaire}</div>}
              </li>
            ))}
          </ol>
        </CarteFiche>
      </div>
      {fenetre === 'modifier' && <DialogueModification reparation={r} {...suite} />}
      {fenetre === 'devis' && <DialogueDevis reparation={r} {...suite} />}
      {fenetre === 'garage' && <DialogueGarage reparation={r} {...suite} />}
      {fenetre === 'retour' && <DialogueRetourGarage reparation={r} {...suite} />}
      {fenetre === 'valider' && (
        <DialogueConfirmation
          titre="Accorder la réparation"
          message={`${r.garage}, devis de ${htg(r.devis)}.`}
          bouton="Accorder"
          url={`${url}/validation`}
          motif="facultatif"
          {...suite}
        />
      )}
      {fenetre === 'papier' && a.papier && (
        <DialogueDecisionPapier
          interimaire={a.papier}
          url={url}
          objet={`${r.vehicule} : ${r.garage}, devis de ${htg(r.devis)}`}
          libelles={{ accorder: 'Réparation accordée', refuser: 'Réparation refusée' }}
          {...suite}
        />
      )}
      {fenetre === 'refuser' && (
        <DialogueConfirmation
          titre="Refuser la réparation"
          message="Le demandeur et la logistique seront prévenus avec ce motif."
          bouton="Refuser"
          url={`${url}/refus`}
          motif="obligatoire"
          {...suite}
        />
      )}
      {fenetre === 'reviser' && (
        <DialogueConfirmation
          titre="Revenir sur la décision du DGA"
          message={r.statut === 'REFUSEE' ? 'La réparation sera accordée.' : 'La réparation sera refusée.'}
          bouton={r.statut === 'REFUSEE' ? 'Accorder' : 'Refuser'}
          url={`${url}/revision`}
          motif="obligatoire"
          {...suite}
        />
      )}
      {fenetre === 'annuler' && (
        <DialogueConfirmation
          titre="Annuler la demande"
          message="La demande est abandonnée. Si le véhicule est hors service, la logistique le remet en service depuis sa fiche."
          bouton="Annuler la demande"
          url={`${url}/annulation`}
          motif="obligatoire"
          {...suite}
        />
      )}
    </section>
  )
}
