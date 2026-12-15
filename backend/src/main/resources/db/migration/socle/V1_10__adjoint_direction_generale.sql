-- Directeur général adjoint (Orelus, 15 déc. 2026) : désigné à la Direction générale, à côté du DG,
-- sans niveau propre dans l'organigramme.
ALTER TABLE direction ADD COLUMN adjoint_id bigint REFERENCES utilisateur (id);
ALTER TABLE direction ADD CONSTRAINT direction_adjoint_dg
    CHECK (adjoint_id IS NULL OR type = 'DIRECTION_GENERALE');
