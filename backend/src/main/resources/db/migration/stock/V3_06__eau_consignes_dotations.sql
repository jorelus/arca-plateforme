-- Eau en bouteilles et gros gallons (D-47, STK-08) : les gallons consignés sont suivis jusqu'au
-- retour des vides au fournisseur (RG-28). Distribution par dotation régulière par service, sans
-- validation (D-50) ; les demandes ponctuelles passent par le circuit des demandes de fournitures.

INSERT INTO stock.categorie_article (code, libelle) VALUES ('EAU', 'Eau (bouteilles et gallons)')
ON CONFLICT DO NOTHING;

ALTER TABLE stock.article
    ADD COLUMN consigne         boolean NOT NULL DEFAULT false,
    ADD COLUMN montant_consigne numeric(14, 2) CHECK (montant_consigne IS NULL OR montant_consigne >= 0);

-- Vides rendus au fournisseur. Ce qui reste à rendre se calcule : reçus (entrées et reprise)
-- moins rendus ; les vides sont ce reste moins les pleins encore en stock.
CREATE TABLE stock.retour_consigne (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    magasin_id    bigint  NOT NULL REFERENCES stock.magasin (id),
    article_id    bigint  NOT NULL REFERENCES stock.article (id),
    quantite      integer NOT NULL CHECK (quantite > 0),
    fournisseur   varchar(200) NOT NULL,
    reference     varchar(50),
    date_retour   date    NOT NULL,
    observations  varchar(500),
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
CREATE INDEX retour_consigne_magasin_article_idx ON stock.retour_consigne (magasin_id, article_id);

-- Dotation régulière d'un service ou d'une direction (D-50) : une quantité d'un article par période.
CREATE TABLE stock.dotation (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    magasin_id    bigint  NOT NULL REFERENCES stock.magasin (id),
    direction_id  bigint  NOT NULL REFERENCES socle.direction (id),
    article_id    bigint  NOT NULL REFERENCES stock.article (id),
    quantite      integer NOT NULL CHECK (quantite > 0),
    periodicite   varchar(15) NOT NULL CHECK (periodicite IN ('HEBDOMADAIRE', 'MENSUELLE')),
    actif         boolean NOT NULL DEFAULT true,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0,
    CONSTRAINT dotation_uk UNIQUE (magasin_id, direction_id, article_id)
);

-- Une distribution par dotation et par période (« 2026-12 » ou « 2026-S50 ») : pas de double remise.
CREATE TABLE stock.distribution_dotation (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dotation_id   bigint  NOT NULL REFERENCES stock.dotation (id),
    periode       varchar(10) NOT NULL,
    quantite      integer NOT NULL CHECK (quantite > 0),
    observations  varchar(500),
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0,
    CONSTRAINT distribution_dotation_uk UNIQUE (dotation_id, periode)
);

ALTER TABLE stock.mouvement ADD COLUMN distribution_dotation_id bigint REFERENCES stock.distribution_dotation (id);
