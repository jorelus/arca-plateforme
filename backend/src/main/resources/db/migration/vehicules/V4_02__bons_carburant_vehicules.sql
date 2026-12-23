-- Bons de carburant pour les véhicules aussi (Orelus, 22 déc. 2026) : un bon est fait soit pour une
-- génératrice du Patrimoine, soit pour un véhicule du parc. Les bons d'un véhicule ont des valeurs fixes
-- (250, 500, 1 000, 2 500, 5 000 et 10 000 gourdes) : on en remet plusieurs à la fois, et le montant est
-- leur total. Les gallons ne sont connus qu'à la station : ils y sont facultatifs.
ALTER TABLE vehicules.bon_carburant
    ALTER COLUMN bien_id DROP NOT NULL,
    ALTER COLUMN gallons DROP NOT NULL,
    ADD COLUMN vehicule_id bigint REFERENCES vehicules.vehicule (id),
    ADD COLUMN kilometrage integer CHECK (kilometrage >= 0),
    ADD CONSTRAINT bon_un_seul_beneficiaire CHECK (num_nonnulls(bien_id, vehicule_id) = 1),
    ADD CONSTRAINT bon_generatrice_gallons CHECK (bien_id IS NULL OR gallons IS NOT NULL),
    ADD CONSTRAINT bon_kilometrage_vehicule CHECK (kilometrage IS NULL OR vehicule_id IS NOT NULL);
COMMENT ON COLUMN vehicules.bon_carburant.kilometrage IS 'Compteur du véhicule au moment du plein, facultatif.';
CREATE INDEX bon_carburant_vehicule_idx ON vehicules.bon_carburant (vehicule_id, date_bon DESC);

CREATE TABLE vehicules.bon_coupure (
    bon_id  bigint  NOT NULL REFERENCES vehicules.bon_carburant (id),
    valeur  integer NOT NULL CHECK (valeur > 0),
    nombre  integer NOT NULL CHECK (nombre > 0),
    PRIMARY KEY (bon_id, valeur)
);
COMMENT ON TABLE vehicules.bon_coupure IS 'Bons remis, par valeur en gourdes. Les valeurs admises sont dans CarburantService.';

-- Le compteur lu au moment du plein est aussi un relevé.
ALTER TABLE vehicules.releve_kilometrage DROP CONSTRAINT releve_kilometrage_origine_check;
ALTER TABLE vehicules.releve_kilometrage ADD CONSTRAINT releve_kilometrage_origine_check
    CHECK (origine IN ('INITIAL', 'RELEVE', 'MISSION', 'ENTRETIEN', 'CARBURANT', 'CORRECTION'));
