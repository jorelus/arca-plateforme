-- File commune de décision DG/DGA (Orelus, 22 déc. 2026) : le DGA décide aussi des congés, le premier
-- des deux qui répond décide ; le DG peut se réserver une demande et revenir, motif écrit, sur une
-- décision du DGA. L'intérim (rôle Direction générale daté) reste possible.

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON r.code = 'DGA' AND p.code = 'RH_CONGE_DECIDER'
ON CONFLICT DO NOTHING;

UPDATE socle.role
SET description = 'Décide des congés avec le DG (file commune : le premier qui répond). Portée : toute l''ARCA.'
WHERE code = 'DGA';

ALTER TABLE rh.demande_conge
    ADD COLUMN reservee_par   bigint REFERENCES socle.utilisateur (id),
    ADD COLUMN decision_titre varchar(3) CHECK (decision_titre IN ('DG', 'DGA'));

ALTER TABLE rh.etape_demande_conge DROP CONSTRAINT etape_demande_conge_nature_check;
ALTER TABLE rh.etape_demande_conge ADD CONSTRAINT etape_demande_conge_nature_check
    CHECK (nature IN ('SOUMISSION', 'MODIFICATION', 'AVIS', 'CONTROLE', 'DECISION', 'ETAPE_PASSEE', 'ANNULATION',
                      'RESERVATION', 'REVISION'));
