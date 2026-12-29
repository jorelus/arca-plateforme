/** Permissions qui ouvrent chaque partie du module RH (menu et pages). « Mes congés » et « Mon dossier » sont ouverts à tous. */
export const ACCES_RH = {
  dossiers: ['RH_DOSSIER_LIRE'],
  presences: ['RH_PRESENCE_CONSULTER', 'RH_PRESENCE_SAISIR'],
  parametres: ['RH_CONGE_PARAMETRER'],
  /** DRH et chefs de service RH : reprise des soldes de congé des agents en poste avant SIGA. */
  reprise: ['RH_DOSSIER_MODIFIER'],
  /** DRH et chefs de service RH : demandes de modification des gestionnaires. */
  validation: ['RH_MODIFICATION_VALIDER'],
  /** Prêts internes : la DRH, puis le DG, ou le DGA s'il l'autorise. */
  prets: ['RH_PRET_VISER', 'RH_PRET_DECIDER'],
  /** Intérims : le DG désigne, ou le DGA s'il l'autorise ; l'administrateur ouvre les accès. */
  interims: ['RH_INTERIM_DESIGNER', 'SOCLE_ROLE_ATTRIBUER'],
  /** Tableau des postes prévus et demandes de poste ; la liste des postes vacants est ouverte à tous. */
  postes: ['RH_POSTE_CONSULTER'],
  /** Plan de formation ; chaque agent voit les siennes dans son dossier. */
  formations: ['RH_FORMATION_CONSULTER'],
  /** Ceux qui traitent des demandes de congé (avis, contrôle, décision). */
  traitement: [
    'RH_CONGE_AVIS_SERVICE',
    'RH_CONGE_AVIS_DIRECTION',
    'RH_CONGE_AVIS_DGA',
    'RH_CONGE_CONTROLER',
    'RH_CONGE_DECIDER',
  ],
}
