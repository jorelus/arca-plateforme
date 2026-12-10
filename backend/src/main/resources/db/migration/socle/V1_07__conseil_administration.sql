-- Conseil d'administration (D-55) : il devient la racine de l'organigramme, au-dessus de la
-- Direction générale, qui lui rend compte. Il n'a pas de données métier, ne figure dans aucun
-- circuit de validation, et aucun compte ni rôle ne s'y rattache : ses membres n'ont pas de compte.

ALTER TABLE direction DROP CONSTRAINT direction_type_check;
ALTER TABLE direction DROP CONSTRAINT direction_racine;
ALTER TABLE direction ALTER COLUMN type TYPE varchar(30);  -- « CONSEIL_ADMINISTRATION » : 22 caractères

-- Code « CA », sauf s'il est déjà pris par une entité saisie à la main.
INSERT INTO direction (code, libelle, sigle, type, parent_id)
SELECT CASE WHEN EXISTS (SELECT 1 FROM direction WHERE code = 'CA') THEN 'CONSEIL' ELSE 'CA' END,
       'Conseil d''administration', 'CA', 'CONSEIL_ADMINISTRATION', NULL;

UPDATE direction SET parent_id = (SELECT id FROM direction WHERE type = 'CONSEIL_ADMINISTRATION')
WHERE type = 'DIRECTION_GENERALE';

ALTER TABLE direction ADD CONSTRAINT direction_type_check
    CHECK (type IN ('CONSEIL_ADMINISTRATION', 'DIRECTION_GENERALE', 'DIRECTION', 'UNITE', 'SERVICE', 'SECTION'));
-- Une seule racine, le conseil ; la Direction générale lui est rattachée.
ALTER TABLE direction ADD CONSTRAINT direction_racine
    CHECK ((type = 'CONSEIL_ADMINISTRATION') = (parent_id IS NULL));
CREATE UNIQUE INDEX direction_conseil_unique ON direction (type) WHERE type = 'CONSEIL_ADMINISTRATION';
CREATE UNIQUE INDEX direction_dg_unique ON direction (type) WHERE type = 'DIRECTION_GENERALE';

COMMENT ON TABLE direction IS
    'Organigramme en arbre : Conseil d''administration (racine, sans compte rattaché), DG, puis '
    'directions et unités (même rang), puis services, puis sections. Une entité retirée reçoit une date_fin.';
COMMENT ON COLUMN direction.responsable_id IS
    'Directeur, coordonnateur (unité), chef de service ou chef de section selon le type. '
    'Toujours vide pour le Conseil d''administration (ses membres n''ont pas de compte).';
