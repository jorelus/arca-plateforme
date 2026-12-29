import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { CarteFiche, EnteteFiche, Ligne, Tuile, type Teinte } from '../composants/Fiche.tsx'
import { useDonnees } from '../composants/outils.ts'
import DialogueAttribution from './DialogueAttribution.tsx'
import DialogueConfirmation from './DialogueConfirmation.tsx'
import { ControlesDeLaMission, DialogueControleDepart } from './ControleVehicule.tsx'
import DialogueRetour from './DialogueRetour.tsx'
import { dateHeure, km } from './formats.ts'
import FormulaireDemande from './FormulaireDemande.tsx'
import { LIBELLES_DEMANDE, LIBELLES_ETAPE, type FicheDemande, type StatutDemande } from './types.ts'

type Fenetre = 'modifier' | 'valider' | 'refuser' | 'annuler' | 'attribuer' | 'controler' | 'retour' | null

/** Couleur de la fiche selon l'état de la demande. */
const TEINTE: Record<StatutDemande, Teinte> = {
  SOUMISE: 'ambre',
  VALIDEE_DIRECTION: 'ambre',
  VALIDEE: 'bleu',
  ATTRIBUEE: 'vert',
  CLOTUREE: 'sarcelle',
  REFUSEE: 'brique',
  ANNULEE: 'brique',
}

/** Fiche d'une demande de véhicule : la mission, le véhicule, l'historique et les actions permises. */
export default function PageDemandeVehicule() {
  const { id } = useParams()
  const { donnees: d, erreur, recharger } = useDonnees<FicheDemande>(`/api/vehicules/demandes/${id}`)
  const [fenetre, setFenetre] = useState<Fenetre>(null)
  if (erreur) return <p className="alerte alerte-erreur">{erreur}</p>
  if (!d) return <p className="chargement">Chargement…</p>
  const url = `/api/vehicules/demandes/${d.demande.id}`
  const suite = {
    onFermer: () => setFenetre(null),
    onFait: () => {
      setFenetre(null)
      recharger()
    },
  }
  const a = d.actions
  return (
    <section>
      <nav className="fil-entite fil-fiche" aria-label="Fil d'Ariane">
        <Link to="/vehicules/demandes">Demandes de véhicule</Link>
        <span>n° {d.demande.id}</span>
      </nav>
      <EnteteFiche
        icone="lieu"
        teinte={TEINTE[d.demande.statut]}
        surtitre={`Demande de véhicule n° ${d.demande.id}`}
        titre={d.demande.destination}
        sousTitre={d.demande.direction}
        pastilles={<span className="pastille">{LIBELLES_DEMANDE[d.demande.statut]}</span>}
        actions={
          Object.values(a).some(Boolean) && (
            <>
              {a.valider && <button onClick={() => setFenetre('valider')}>Valider</button>}
              {a.attribuer && (
                <button className={d.vehiculeId ? 'secondaire' : ''} onClick={() => setFenetre('attribuer')}>
                  {d.vehiculeId ? 'Changer de véhicule ou de chauffeur' : 'Attribuer un véhicule'}
                </button>
              )}
              {a.controler && (
                <button className={a.retour ? 'secondaire' : ''} onClick={() => setFenetre('controler')}>
                  Contrôler avant le départ
                </button>
              )}
              {a.retour && <button onClick={() => setFenetre('retour')}>Enregistrer le retour</button>}
              {a.modifier && (
                <button className="secondaire" onClick={() => setFenetre('modifier')}>
                  Modifier
                </button>
              )}
              {a.refuser && (
                <button className="secondaire" onClick={() => setFenetre('refuser')}>
                  Refuser
                </button>
              )}
              {a.annuler && (
                <button className="secondaire" onClick={() => setFenetre('annuler')}>
                  Annuler la demande
                </button>
              )}
            </>
          )
        }
        tuiles={
          <>
            <Tuile libelle="Départ" icone="calendrier" teinte="bleu">
              {dateHeure(d.demande.depart)}
            </Tuile>
            <Tuile libelle={d.retourEffectif ? 'Revenu' : 'Retour prévu'} icone="entree" teinte="violet">
              {dateHeure(d.retourEffectif ?? d.demande.retour)}
            </Tuile>
            <Tuile libelle="Véhicule" icone="vehicule" teinte="sarcelle">
              {d.demande.vehicule ?? <span className="non-renseigne">Pas encore attribué</span>}
            </Tuile>
            <Tuile libelle="Chauffeur" icone="personne" teinte="vert">
              {d.demande.conducteur ?? <span className="non-renseigne">{d.avecChauffeur ? 'Demandé' : 'Sans chauffeur'}</span>}
            </Tuile>
          </>
        }
      />
      <div className="grille-cartes">
        <CarteFiche titre="Mission" icone="lieu" teinte="violet">
          <Ligne libelle="Motif">{d.motif}</Ligne>
          <Ligne libelle="Demandeur">{d.demande.demandeur}</Ligne>
          <Ligne libelle="Direction ou service">{d.demande.direction}</Ligne>
          <Ligne libelle="Passagers">{d.demande.passagers}</Ligne>
          <Ligne libelle="Chauffeur">{d.avecChauffeur ? 'Demandé' : 'Non demandé'}</Ligne>
        </CarteFiche>
        {d.demande.statut === 'CLOTUREE' && (
          <CarteFiche titre="Retour" icone="entree" teinte="vert">
            <Ligne libelle="Compteur au départ">{km(d.kilometrageDepart)}</Ligne>
            <Ligne libelle="Compteur au retour">{km(d.kilometrageRetour)}</Ligne>
            <Ligne libelle="Distance">{km((d.kilometrageRetour ?? 0) - (d.kilometrageDepart ?? 0))}</Ligne>
            <Ligne libelle="Autre problème">{d.probleme ?? 'Aucun'}</Ligne>
          </CarteFiche>
        )}
        {d.vehiculeId != null && (d.demande.statut === 'ATTRIBUEE' || d.demande.statut === 'CLOTUREE') && (
          <ControlesDeLaMission key={d.version} demandeId={d.demande.id} vehiculeId={d.vehiculeId} terminee={d.demande.statut === 'CLOTUREE'} />
        )}
        <CarteFiche titre="Historique" icone="frise" teinte="bleu" libre>
          <ol className="tdb-liste">
            {d.etapes.map((e, i) => (
              <li key={i}>
                <strong>{LIBELLES_ETAPE[e.nature] ?? e.nature}</strong> par {e.auteur}, le {dateHeure(e.date)}
                {e.commentaire && <div className="discret">{e.commentaire}</div>}
              </li>
            ))}
          </ol>
        </CarteFiche>
      </div>
      {fenetre === 'modifier' && (
        <FormulaireDemande demande={d} onFermer={suite.onFermer} onEnregistre={suite.onFait} />
      )}
      {fenetre === 'attribuer' && <DialogueAttribution demande={d} {...suite} />}
      {fenetre === 'controler' && <DialogueControleDepart demandeId={d.demande.id} vehicule={d.demande.vehicule ?? ''} {...suite} />}
      {fenetre === 'retour' && (
        <DialogueRetour demandeId={d.demande.id} vehicule={d.demande.vehicule ?? ''} kilometrage={d.kilometrageVehicule ?? 0} {...suite} />
      )}
      {fenetre === 'valider' && (
        <DialogueConfirmation
          titre="Valider la demande"
          message="Le demandeur et la personne suivante du circuit seront prévenus."
          bouton="Valider"
          url={`${url}/validation`}
          motif="facultatif"
          {...suite}
        />
      )}
      {fenetre === 'refuser' && (
        <DialogueConfirmation
          titre="Refuser la demande"
          message="Le demandeur sera prévenu avec ce motif."
          bouton="Refuser"
          url={`${url}/refus`}
          motif="obligatoire"
          {...suite}
        />
      )}
      {fenetre === 'annuler' && (
        <DialogueConfirmation
          titre="Annuler la demande"
          message="La demande est abandonnée et le véhicule réservé est libéré."
          bouton="Annuler la demande"
          url={`${url}/annulation`}
          motif="facultatif"
          {...suite}
        />
      )}
    </section>
  )
}
