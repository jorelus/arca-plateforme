-- Cellules rattachées à la Direction générale (Orelus, 15 déc. 2026) : même rang qu'une unité.
ALTER TABLE direction DROP CONSTRAINT direction_type_check;
ALTER TABLE direction ADD CONSTRAINT direction_type_check
    CHECK (type IN ('CONSEIL_ADMINISTRATION', 'DIRECTION_GENERALE', 'DIRECTION', 'UNITE', 'CELLULE', 'SERVICE', 'SECTION'));
