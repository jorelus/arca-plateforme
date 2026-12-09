-- Inventaires (STK-05) et reprise de l'inventaire initial (STK-06).
-- Pendant un inventaire, les entrées et les sorties du magasin sont suspendues : la quantité
-- théorique relevée à l'ouverture reste celle du magasin jusqu'à la validation.

CREATE TABLE stock.inventaire (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    magasin_id    bigint NOT NULL REFERENCES stock.magasin (id),
    nature        varchar(15) NOT NULL CHECK (nature IN ('PERIODIQUE', 'REPRISE')),
    statut        varchar(15) NOT NULL DEFAULT 'EN_COURS' CHECK (statut IN ('EN_COURS', 'VALIDE', 'ABANDONNE')),
    ouvert_le     timestamptz NOT NULL,
    ouvert_par    bigint NOT NULL REFERENCES socle.utilisateur (id),
    clos_le       timestamptz,
    clos_par      bigint REFERENCES socle.utilisateur (id),
    observations  varchar(500),
    motif_abandon varchar(500),
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
-- Un seul inventaire en cours par magasin.
CREATE UNIQUE INDEX inventaire_un_en_cours_uk ON stock.inventaire (magasin_id) WHERE statut = 'EN_COURS';

CREATE TABLE stock.ligne_inventaire (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    inventaire_id       bigint  NOT NULL REFERENCES stock.inventaire (id),
    article_id          bigint  NOT NULL REFERENCES stock.article (id),
    quantite_theorique  integer NOT NULL CHECK (quantite_theorique >= 0),
    quantite_comptee    integer CHECK (quantite_comptee >= 0),
    justification       varchar(500),
    CONSTRAINT ligne_inventaire_article_uk UNIQUE (inventaire_id, article_id)
);

ALTER TABLE stock.mouvement ADD COLUMN inventaire_id bigint REFERENCES stock.inventaire (id);
