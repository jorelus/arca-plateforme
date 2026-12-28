/** Pastilles de couleur pour l'état des véhicules, des demandes et des réparations. */
import {
  LIBELLES_DEMANDE,
  LIBELLES_ETAT,
  LIBELLES_REPARATION,
  LIBELLES_STATUT,
  type EtatEcheance,
  type StatutDemande,
  type StatutReparation,
  type StatutVehicule,
} from './types.ts'

const COULEUR_VEHICULE: Record<StatutVehicule, string> = {
  EN_SERVICE: 'verte',
  EN_ENTRETIEN: 'ambre',
  HORS_SERVICE: 'brique',
  REFORME: 'grise',
}
const COULEUR_DEMANDE: Record<StatutDemande, string> = {
  SOUMISE: 'ambre',
  VALIDEE_DIRECTION: 'ambre',
  VALIDEE: 'bleue',
  ATTRIBUEE: 'verte',
  CLOTUREE: 'grise',
  REFUSEE: 'brique',
  ANNULEE: 'grise',
}
const COULEUR_REPARATION: Record<StatutReparation, string> = {
  DEMANDEE: 'ambre',
  A_VALIDER_DAB: 'ambre',
  A_VALIDER_DG: 'ambre',
  VALIDEE: 'bleue',
  EN_REPARATION: 'bleue',
  TERMINEE: 'verte',
  REFUSEE: 'brique',
  ANNULEE: 'grise',
}
const COULEUR_ETAT: Record<EtatEcheance, string> = { DEPASSEE: 'brique', PROCHE: 'ambre', A_VENIR: 'grise' }

export const PastilleVehicule = ({ statut }: { statut: StatutVehicule }) => (
  <span className={`pastille pastille-${COULEUR_VEHICULE[statut]}`}>{LIBELLES_STATUT[statut]}</span>
)
export const PastilleDemande = ({ statut }: { statut: StatutDemande }) => (
  <span className={`pastille pastille-${COULEUR_DEMANDE[statut]}`}>{LIBELLES_DEMANDE[statut]}</span>
)
export const PastilleReparation = ({ statut }: { statut: StatutReparation }) => (
  <span className={`pastille pastille-${COULEUR_REPARATION[statut]}`}>{LIBELLES_REPARATION[statut]}</span>
)
export const PastilleEtat = ({ etat }: { etat: EtatEcheance }) => (
  <span className={`pastille pastille-${COULEUR_ETAT[etat]}`}>{LIBELLES_ETAT[etat]}</span>
)
const LIBELLES_PERMIS: Record<EtatEcheance, string> = { DEPASSEE: 'Expiré', PROCHE: 'À renouveler', A_VENIR: 'Valable' }
export const PastillePermis = ({ etat }: { etat: EtatEcheance }) => (
  <span className={`pastille pastille-${{ DEPASSEE: 'brique', PROCHE: 'ambre', A_VENIR: 'verte' }[etat]}`}>{LIBELLES_PERMIS[etat]}</span>
)
