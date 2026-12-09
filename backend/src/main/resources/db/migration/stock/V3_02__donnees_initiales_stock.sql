-- Données de départ du module Stock : catégories proposées, permissions et rôle du gestionnaire.
-- Le magasin se crée dans l'interface, rattaché au service qui le gère (D-30).

INSERT INTO stock.categorie_article (code, libelle) VALUES
    ('BUREAU',       'Fournitures de bureau'),
    ('PAPIER',       'Papier et impression'),
    ('INFORMATIQUE', 'Consommables informatiques'),
    ('ENTRETIEN',    'Produits d''entretien'),
    ('DIVERS',       'Divers');

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('STOCK_CATALOGUE_LIRE', 'STOCK', 'Consulter le catalogue des articles', false),
    ('STOCK_ARTICLE_GERER',  'STOCK', 'Créer ou modifier les articles et leurs catégories', false),
    ('STOCK_MAGASIN_GERER',  'STOCK', 'Créer ou modifier un magasin', true),
    ('STOCK_GERER',          'STOCK', 'Gérer le stock d''un magasin : entrées, sorties, inventaires', true),
    ('STOCK_CONSULTER',      'STOCK', 'Consulter les quantités, les mouvements et les demandes', false);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('GESTIONNAIRE_STOCK', 'Gestionnaire de stock',
     'Gère articles, entrées, sorties et inventaires du magasin de son service (section 3).', 'STOCK', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.module = 'STOCK'
WHERE r.code = 'GESTIONNAIRE_STOCK';

-- Lecture seule pour la Direction générale, l'auditeur interne et l'administrateur (D-12).
INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON p.code IN ('STOCK_CATALOGUE_LIRE', 'STOCK_CONSULTER')
WHERE r.code IN ('DIRECTION_GENERALE', 'AUDITEUR_INTERNE', 'ADMIN_PLATEFORME');
