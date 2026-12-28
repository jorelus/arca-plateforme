-- Réserve de carburant (Orelus, 28 déc. 2026) : carburant acheté en gros, en citerne ou en fûts, avec sa facture. Les
-- sorties sont des bons de carburant (de_reserve) ; leur montant est la part de l'achat, au prix moyen.
CREATE TABLE vehicules.mouvement_reserve (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type            varchar(10) NOT NULL CHECK (type IN ('ACHAT', 'CONTROLE')),
    date_mouvement  date NOT NULL,
    carburant       varchar(20) NOT NULL CHECK (carburant IN ('GAZOLINE', 'DIESEL')),
    gallons         numeric(10, 2) NOT NULL,
    montant         numeric(14, 2) NOT NULL,
    mesure          numeric(10, 2) CHECK (mesure >= 0),
    fournisseur     varchar(150),
    facture         varchar(100),
    observations    varchar(500),
    cree_le         timestamptz NOT NULL DEFAULT now(),
    cree_par        bigint,
    modifie_le      timestamptz,
    modifie_par     bigint,
    version         integer NOT NULL DEFAULT 0,
    CONSTRAINT reserve_achat_positif CHECK (type <> 'ACHAT' OR (gallons > 0 AND montant > 0)),
    CONSTRAINT reserve_controle_mesure CHECK ((type = 'CONTROLE') = (mesure IS NOT NULL))
);
CREATE INDEX mouvement_reserve_date_idx ON vehicules.mouvement_reserve (carburant, date_mouvement DESC);
COMMENT ON COLUMN vehicules.mouvement_reserve.gallons IS 'Gallons achetés, ou écart trouvé au contrôle : négatif s''il en manque.';
COMMENT ON COLUMN vehicules.mouvement_reserve.mesure IS 'Gallons mesurés dans la réserve, pour un contrôle.';

ALTER TABLE vehicules.bon_carburant
    ADD COLUMN de_reserve boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT bon_de_reserve_complet CHECK (NOT de_reserve OR (NOT achat_direct AND direction_id IS NULL
        AND gallons IS NOT NULL AND (vehicule_id IS NULL OR kilometrage IS NOT NULL)));
COMMENT ON COLUMN vehicules.bon_carburant.de_reserve IS 'Carburant pris dans la réserve : la facture est celle de l''achat en gros.';
CREATE INDEX bon_carburant_reserve_idx ON vehicules.bon_carburant (carburant) WHERE de_reserve;

ALTER TABLE vehicules.facture DROP CONSTRAINT facture_nature_check;
ALTER TABLE vehicules.facture ADD CONSTRAINT facture_nature_check
    CHECK (nature IN ('VEHICULE', 'BONS', 'PLEIN', 'RESERVE', 'GENERATRICE', 'ENTRETIEN', 'PIECE', 'PAPIER', 'ACCIDENT'));
