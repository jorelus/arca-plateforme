-- Demande de congé modifiable ou supprimable par le demandeur tant qu'aucun supérieur n'a réagi
-- (Orelus, 16 déc. 2026) : l'historique garde la trace de chaque modification.
ALTER TABLE rh.etape_demande_conge DROP CONSTRAINT etape_demande_conge_nature_check;
ALTER TABLE rh.etape_demande_conge ADD CONSTRAINT etape_demande_conge_nature_check
    CHECK (nature IN ('SOUMISSION', 'MODIFICATION', 'AVIS', 'CONTROLE', 'DECISION', 'ETAPE_PASSEE', 'ANNULATION'));
