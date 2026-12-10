/** Permissions qui ouvrent chaque partie du module Patrimoine (menu et pages). « Mes biens » est ouvert à tous. */
export const ACCES_PATRIMOINE = {
  gerer: ['PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_LOGISTIQUE_GERER'],
  lire: ['PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_LOGISTIQUE_GERER', 'PATRIMOINE_CONSULTER'],
  /** Logiciels et licences : matériel informatique seulement (D-25). */
  licences: ['PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_CONSULTER'],
  /** Le magasinier sert les pièces demandées pour une maintenance. */
  pieces: ['STOCK_GERER'],
}
