-- Magasins, catalogue des articles, quantités en stock, entrées et mouvements.
-- Principes : rien ne se supprime (désactivation), quantités entières, jamais négatives (RG-14),
-- mouvements en ajout seul pour garder la traçabilité complète du stock.

-- D-30 : un seul magasin en V1, mais chaque quantité et chaque mouvement porte son magasin.
CREATE TABLE stock.magasin (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code          varchar(20)  NOT NULL UNIQUE,
    libelle       varchar(150) NOT NULL,
    direction_id  bigint NOT NULL REFERENCES socle.direction (id),
    actif         boolean NOT NULL DEFAULT true,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN stock.magasin.direction_id IS 'Service gestionnaire du magasin (cloisonnement, RG-05) : en général la logistique.';

CREATE TABLE stock.categorie_article (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code         varchar(20)  NOT NULL UNIQUE,
    libelle      varchar(100) NOT NULL,
    actif        boolean NOT NULL DEFAULT true,
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0
);

-- STK-01 : catalogue commun à toute l'ARCA.
CREATE TABLE stock.article (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code          varchar(30)  NOT NULL,
    libelle       varchar(200) NOT NULL,
    description   varchar(500),
    categorie_id  bigint NOT NULL REFERENCES stock.categorie_article (id),
    unite         varchar(30)  NOT NULL,
    seuil_alerte  integer NOT NULL DEFAULT 0 CHECK (seuil_alerte >= 0),
    actif         boolean NOT NULL DEFAULT true,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX article_code_uk ON stock.article (upper(code));
CREATE INDEX article_categorie_idx ON stock.article (categorie_id);

-- Quantité d'un article dans un magasin. RG-14 : jamais négative.
CREATE TABLE stock.stock_article (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    article_id  bigint  NOT NULL REFERENCES stock.article (id),
    magasin_id  bigint  NOT NULL REFERENCES stock.magasin (id),
    quantite    integer NOT NULL DEFAULT 0,
    CONSTRAINT stock_article_uk UNIQUE (article_id, magasin_id),
    CONSTRAINT stock_article_non_negatif CHECK (quantite >= 0)
);

-- STK-02 : une livraison (bon de livraison) regroupe plusieurs lignes d'entrée.
CREATE TABLE stock.entree (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    magasin_id            bigint NOT NULL REFERENCES stock.magasin (id),
    fournisseur           varchar(200) NOT NULL,
    numero_bon_livraison  varchar(50),
    date_reception        date NOT NULL,
    observations          varchar(500),
    cree_le               timestamptz NOT NULL DEFAULT now(),
    cree_par              bigint,
    modifie_le            timestamptz,
    modifie_par           bigint,
    version               integer NOT NULL DEFAULT 0
);
CREATE INDEX entree_magasin_idx ON stock.entree (magasin_id, date_reception);

-- Tout changement de quantité passe par un mouvement : entrée, sortie, ajustement d'inventaire,
-- reprise de l'inventaire initial. La quantité est signée (négative pour une sortie).
CREATE TABLE stock.mouvement (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    magasin_id        bigint  NOT NULL REFERENCES stock.magasin (id),
    article_id        bigint  NOT NULL REFERENCES stock.article (id),
    type              varchar(20) NOT NULL
                      CHECK (type IN ('ENTREE', 'SORTIE', 'AJUSTEMENT', 'REPRISE')),
    quantite          integer NOT NULL CHECK (quantite <> 0),
    quantite_apres    integer NOT NULL CHECK (quantite_apres >= 0),
    prix_unitaire     numeric(14, 2) CHECK (prix_unitaire IS NULL OR prix_unitaire >= 0),  -- D-32 : facultatif
    entree_id         bigint REFERENCES stock.entree (id),
    direction_beneficiaire_id bigint REFERENCES socle.direction (id),
    motif             varchar(500),
    date_mouvement    timestamptz NOT NULL DEFAULT now(),
    cree_par          bigint,
    CONSTRAINT mouvement_sens CHECK (
        (type = 'ENTREE' AND quantite > 0 AND entree_id IS NOT NULL)
     OR (type = 'SORTIE' AND quantite < 0)
     OR (type IN ('AJUSTEMENT', 'REPRISE')))
);
CREATE INDEX mouvement_article_idx ON stock.mouvement (article_id, magasin_id, date_mouvement);
CREATE INDEX mouvement_magasin_date_idx ON stock.mouvement (magasin_id, date_mouvement);

-- Un mouvement enregistré ne se modifie ni ne se supprime : on corrige par un nouveau mouvement.
CREATE FUNCTION stock.mouvement_interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Un mouvement de stock ne se modifie ni ne se supprime.';
END $$;

CREATE TRIGGER mouvement_ajout_seul
    BEFORE UPDATE OR DELETE ON stock.mouvement
    FOR EACH ROW EXECUTE FUNCTION stock.mouvement_interdire_modification();
CREATE TRIGGER mouvement_pas_de_vidage
    BEFORE TRUNCATE ON stock.mouvement
    FOR EACH STATEMENT EXECUTE FUNCTION stock.mouvement_interdire_modification();
