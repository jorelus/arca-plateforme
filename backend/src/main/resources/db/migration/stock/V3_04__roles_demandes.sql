-- Permissions et rôles du circuit des demandes de fournitures (section 3 du dossier, D-31).
-- « Chef de service » et « Directeur » sont des rôles transverses : le module RH leur ajoutera
-- l'avis sur les congés. Leur portée (le service ou la direction) se donne à l'attribution.

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('STOCK_DEMANDE_CREER',              'STOCK', 'Faire une demande de fournitures pour son service', false),
    ('STOCK_DEMANDE_VALIDER_SERVICE',    'STOCK', 'Valider ou refuser les demandes de fournitures de son service (1er niveau)', false),
    ('STOCK_DEMANDE_VALIDER_DIRECTION',  'STOCK', 'Valider ou refuser les demandes de fournitures de sa direction (2e niveau)', false);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('DEMANDEUR_FOURNITURES', 'Demandeur de fournitures',
     'Fait les demandes de fournitures de son service (section 3).', 'STOCK', true, false),
    ('CHEF_SERVICE', 'Chef de service',
     'Valide les demandes de son service : fournitures, puis congés (section 3).', 'SOCLE', true, false),
    ('DIRECTEUR', 'Directeur',
     'Valide en second les demandes de fournitures de sa direction (D-31) et donne son avis sur les congés.', 'SOCLE', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON p.code IN ('STOCK_CATALOGUE_LIRE', 'STOCK_DEMANDE_CREER')
WHERE r.code IN ('DEMANDEUR_FOURNITURES', 'CHEF_SERVICE', 'DIRECTEUR', 'GESTIONNAIRE_STOCK')
ON CONFLICT DO NOTHING;

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'STOCK_DEMANDE_VALIDER_SERVICE'
WHERE r.code = 'CHEF_SERVICE';

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'STOCK_DEMANDE_VALIDER_DIRECTION'
WHERE r.code = 'DIRECTEUR';
