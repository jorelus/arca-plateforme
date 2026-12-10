/** Permissions qui ouvrent chaque partie du module Certificats d'agrément (menu et pages). */
export const ACCES_AGREMENT = {
  disponibilite: ['AGREMENT_NOM_RECHERCHER', 'AGREMENT_COMPAGNIE_GERER'],
  registre: ['AGREMENT_REGISTRE_CONSULTER', 'AGREMENT_COMPAGNIE_GERER', 'AGREMENT_CERTIFICAT_GENERER'],
  compagnies: ['AGREMENT_REGISTRE_CONSULTER', 'AGREMENT_COMPAGNIE_GERER'],
  sysadec: ['AGREMENT_COMPAGNIE_GERER'],
  siteWeb: ['AGREMENT_COMPAGNIE_GERER'],
  parametres: ['AGREMENT_PARAMETRER'],
}
