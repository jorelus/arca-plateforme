-- Demandes de fournitures (STK-03), validées par le chef de service puis par le directeur (D-31, RG-15),
-- puis, si le magasin relève d'une autre direction, par le directeur de celle-ci (D-43),
-- servies en tout ou partie par le gestionnaire de stock.

CREATE TABLE stock.demande (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    direction_id  bigint NOT NULL REFERENCES socle.direction (id),
    demandeur_id  bigint NOT NULL REFERENCES socle.utilisateur (id),
    magasin_id    bigint NOT NULL REFERENCES stock.magasin (id),
    objet         varchar(500),
    statut        varchar(25) NOT NULL
                  CHECK (statut IN ('SOUMISE', 'VALIDEE_CHEF', 'VALIDEE_DIRECTION', 'VALIDEE', 'PARTIELLEMENT_SERVIE', 'SERVIE',
                                    'CLOTUREE', 'REFUSEE', 'ANNULEE')),
    soumise_le    timestamptz NOT NULL,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
CREATE INDEX demande_direction_statut_idx ON stock.demande (direction_id, statut);
CREATE INDEX demande_magasin_statut_idx ON stock.demande (magasin_id, statut);
CREATE INDEX demande_demandeur_idx ON stock.demande (demandeur_id, soumise_le DESC);
COMMENT ON COLUMN stock.demande.direction_id IS 'Service demandeur : il détermine le chef de service et le directeur qui valident (D-31).';

CREATE TABLE stock.ligne_demande (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id         bigint  NOT NULL REFERENCES stock.demande (id),
    article_id         bigint  NOT NULL REFERENCES stock.article (id),
    quantite_demandee  integer NOT NULL CHECK (quantite_demandee > 0),
    quantite_servie    integer NOT NULL DEFAULT 0 CHECK (quantite_servie >= 0),
    CONSTRAINT ligne_demande_article_uk UNIQUE (demande_id, article_id),
    CONSTRAINT ligne_demande_pas_plus_que_demande CHECK (quantite_servie <= quantite_demandee)
);

-- Chaque étape de la demande, avec son auteur et sa date : c'est l'historique affiché à l'agent.
CREATE TABLE stock.etape_demande (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id  bigint NOT NULL REFERENCES stock.demande (id),
    nature      varchar(25) NOT NULL
                CHECK (nature IN ('SOUMISSION', 'VALIDATION_CHEF', 'VALIDATION_DIRECTEUR', 'VALIDATION_FINALE', 'REFUS',
                                  'SERVICE',
                                  'CLOTURE', 'ANNULATION')),
    auteur_id   bigint NOT NULL REFERENCES socle.utilisateur (id),
    date_etape  timestamptz NOT NULL,
    commentaire varchar(500)
);
CREATE INDEX etape_demande_demande_idx ON stock.etape_demande (demande_id, date_etape);

ALTER TABLE stock.mouvement ADD COLUMN ligne_demande_id bigint REFERENCES stock.ligne_demande (id);
CREATE INDEX mouvement_ligne_demande_idx ON stock.mouvement (ligne_demande_id) WHERE ligne_demande_id IS NOT NULL;
