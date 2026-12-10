/** Permissions qui ouvrent chaque partie du module RH (menu et pages). « Mes congés » et « Mon dossier » sont ouverts à tous. */
export const ACCES_RH = {
  dossiers: ['RH_DOSSIER_LIRE'],
  presences: ['RH_PRESENCE_CONSULTER', 'RH_PRESENCE_SAISIR'],
  parametres: ['RH_CONGE_PARAMETRER'],
  /** Ceux qui traitent des demandes de congé (avis, contrôle, décision). */
  traitement: [
    'RH_CONGE_AVIS_SERVICE',
    'RH_CONGE_AVIS_DIRECTION',
    'RH_CONGE_AVIS_DGA',
    'RH_CONGE_CONTROLER',
    'RH_CONGE_DECIDER',
  ],
}
