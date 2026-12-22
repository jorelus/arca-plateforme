-- Prêts internes : file commune du DG et du DGA (Orelus, 22 déc. 2026), voir DecisionDirectionGenerale.
ALTER TABLE rh.pret
    ADD COLUMN reserve_par     bigint REFERENCES socle.utilisateur (id),
    ADD COLUMN reserve_le      timestamptz,
    ADD COLUMN decide_a        varchar(3) CHECK (decide_a IN ('DG', 'DGA')),
    ADD COLUMN motif_revision  varchar(500),
    ADD CONSTRAINT pret_reserve_check CHECK ((reserve_par IS NULL) = (reserve_le IS NULL));
COMMENT ON COLUMN rh.pret.reserve_par IS 'Le DG s''est réservé la demande : le DGA la voit, mais ne décide plus.';
COMMENT ON COLUMN rh.pret.decide_a IS 'Titre de la dernière décision ; vide si la DRH a refusé avant.';
COMMENT ON COLUMN rh.pret.motif_revision IS 'Motif du DG quand il est revenu sur la décision du DGA.';
