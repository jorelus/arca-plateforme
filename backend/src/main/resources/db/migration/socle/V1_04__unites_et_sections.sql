-- Organigramme : une unité est de rang direction (rattachée à la DG, dirigée par un coordonnateur,
-- peut comprendre des services). Le quatrième niveau, sous les services, devient la section.

-- Les anciennes « unités » rattachées à un service deviennent des sections.
ALTER TABLE direction DROP CONSTRAINT direction_type_check;
UPDATE direction d SET type = 'SECTION'
FROM direction p
WHERE d.parent_id = p.id AND d.type = 'UNITE' AND p.type = 'SERVICE';

ALTER TABLE direction ADD CONSTRAINT direction_type_check
    CHECK (type IN ('DIRECTION_GENERALE', 'DIRECTION', 'UNITE', 'SERVICE', 'SECTION'));

COMMENT ON TABLE direction IS
    'Organigramme en arbre : DG, puis directions et unités (même rang), puis services, puis sections. '
    'Une entité retirée reçoit une date_fin.';
COMMENT ON COLUMN direction.responsable_id IS
    'Directeur, coordonnateur (unité), chef de service ou chef de section selon le type.';
