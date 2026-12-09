/** Permissions qui ouvrent chaque partie du module Stock (menu et pages). */
export const ACCES_STOCK = {
  demandes: [
    'STOCK_DEMANDE_CREER',
    'STOCK_DEMANDE_VALIDER_SERVICE',
    'STOCK_DEMANDE_VALIDER_DIRECTION',
    'STOCK_GERER',
    'STOCK_CONSULTER',
  ],
  magasin: ['STOCK_GERER', 'STOCK_CONSULTER', 'STOCK_MAGASIN_GERER'],
  catalogue: ['STOCK_CATALOGUE_LIRE', 'STOCK_ARTICLE_GERER'],
}
