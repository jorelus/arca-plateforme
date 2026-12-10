-- Permissions, rôles et catégories de départ du module Patrimoine et équipements.
-- D-25 : le service informatique gère le matériel informatique, la logistique le mobilier et les
-- équipements non informatiques. Chaque gestionnaire ne gère que les biens de son domaine et du
-- service que couvre sa portée. La DG et l'auditeur interne consultent (lecture seule) ;
-- l'administrateur de la plateforme n'a aucun droit métier. Chaque agent voit les biens qui lui
-- sont affectés sans permission particulière (RG-25).

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE', 'Gérer le matériel informatique : inventaire, affectations, réforme', false),
    ('PATRIMOINE_LOGISTIQUE_GERER',   'PATRIMOINE', 'Gérer le mobilier et les équipements non informatiques : inventaire, affectations, réforme', false),
    ('PATRIMOINE_CONSULTER',          'PATRIMOINE', 'Consulter l''inventaire des biens et leurs affectations', false);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('GESTIONNAIRE_PARC_INFORMATIQUE', 'Gestionnaire du parc informatique',
     'Service informatique : tient l''inventaire du matériel informatique, l''affecte et le réforme (D-25).',
     'PATRIMOINE', true, false),
    ('GESTIONNAIRE_PATRIMOINE', 'Gestionnaire du patrimoine',
     'Logistique : tient l''inventaire du mobilier et des équipements non informatiques, les affecte et les réforme (D-25).',
     'PATRIMOINE', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'PATRIMOINE_INFORMATIQUE_GERER'
WHERE r.code = 'GESTIONNAIRE_PARC_INFORMATIQUE';

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'PATRIMOINE_LOGISTIQUE_GERER'
WHERE r.code = 'GESTIONNAIRE_PATRIMOINE';

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'PATRIMOINE_CONSULTER'
WHERE r.code IN ('DIRECTION_GENERALE', 'AUDITEUR_INTERNE');

-- Catégories de départ (INF-11), modifiables dans l'interface.
INSERT INTO patrimoine.categorie (code, libelle, domaine, champs_informatiques) VALUES
    ('INF', 'Matériel informatique',  'INFORMATIQUE', true),
    ('MOB', 'Mobilier',               'LOGISTIQUE',   false),
    ('BUR', 'Matériel de bureau',     'LOGISTIQUE',   false),
    ('TEC', 'Équipement technique',   'LOGISTIQUE',   false);
