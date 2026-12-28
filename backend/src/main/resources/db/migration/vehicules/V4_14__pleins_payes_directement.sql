-- Plein d'un véhicule payé directement à la station, sans bons (Orelus, 28 déc. 2026) : le montant est libre, et il a sa
-- propre facture, alors que les bons sont déjà payés par la facture de leur paquet.
ALTER TABLE vehicules.bon_carburant
    ADD COLUMN achat_direct boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT bon_achat_direct_complet CHECK (NOT achat_direct
        OR (vehicule_id IS NOT NULL AND direction_id IS NULL AND gallons IS NOT NULL AND kilometrage IS NOT NULL));
COMMENT ON COLUMN vehicules.bon_carburant.achat_direct IS 'Plein payé à la station, sans bons de valeur.';

ALTER TABLE vehicules.facture DROP CONSTRAINT facture_nature_check;
ALTER TABLE vehicules.facture ADD CONSTRAINT facture_nature_check
    CHECK (nature IN ('VEHICULE', 'BONS', 'PLEIN', 'GENERATRICE', 'ENTRETIEN', 'PIECE', 'PAPIER', 'ACCIDENT'));
