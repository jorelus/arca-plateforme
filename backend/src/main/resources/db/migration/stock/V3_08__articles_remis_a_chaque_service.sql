-- Ce que chaque service d'une demande a remis : la personne qui reçoit le lit avant de signer (Orelus, 28 déc. 2026).
ALTER TABLE stock.etape_demande ADD COLUMN articles_remis text;
COMMENT ON COLUMN stock.etape_demande.articles_remis IS
    'Articles et quantités remis à cette étape de service ; vide pour les autres étapes et les services d''avant V3_08.';
