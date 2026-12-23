-- Stock de bons de carburant de la logistique (Orelus, 23 déc. 2026) : chaque bon acheté porte un numéro de
-- série, unique pour sa valeur. On sait à tout moment où il est : au stock, chez une direction ou une
-- personne (dotation_id), donné pour un véhicule (bon_id), ou perdu.
CREATE TABLE vehicules.lot_bons (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    valeur          integer     NOT NULL CHECK (valeur > 0),
    premier         varchar(30) NOT NULL,
    dernier         varchar(30) NOT NULL,
    nombre          integer     NOT NULL CHECK (nombre > 0),
    date_achat      date        NOT NULL,
    fournisseur     varchar(150),
    facture         varchar(100),
    observations    varchar(500),
    cree_le         timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE vehicules.bon_numerote (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id       bigint      NOT NULL REFERENCES vehicules.lot_bons (id) ON DELETE CASCADE,
    rang         integer     NOT NULL,
    valeur       integer     NOT NULL,
    numero       varchar(30) NOT NULL,
    dotation_id  bigint REFERENCES vehicules.dotation_carburant (id),
    bon_id       bigint REFERENCES vehicules.bon_carburant (id),
    perdu_le     date,
    motif_perte  varchar(500),
    CONSTRAINT bon_numerote_uk UNIQUE (valeur, numero),
    CONSTRAINT bon_numerote_perte CHECK ((perdu_le IS NULL) = (motif_perte IS NULL))
);
CREATE INDEX bon_numerote_lot_idx ON vehicules.bon_numerote (lot_id, rang);
CREATE INDEX bon_numerote_dotation_idx ON vehicules.bon_numerote (dotation_id) WHERE dotation_id IS NOT NULL;
CREATE INDEX bon_numerote_bon_idx ON vehicules.bon_numerote (bon_id) WHERE bon_id IS NOT NULL;
CREATE INDEX bon_numerote_stock_idx ON vehicules.bon_numerote (valeur, lot_id, rang)
    WHERE dotation_id IS NULL AND bon_id IS NULL AND perdu_le IS NULL;
COMMENT ON COLUMN vehicules.bon_numerote.rang IS 'Place dans le lot : deux rangs qui se suivent sont deux numéros qui se suivent.';
