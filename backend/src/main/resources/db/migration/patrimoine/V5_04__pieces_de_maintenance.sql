-- Pièces de rechange d'une maintenance (INF-06). Décision d'Orelus (10 déc.) : le gestionnaire du
-- parc les demande depuis la maintenance, le gestionnaire de stock les sert depuis le magasin, sans
-- passer par le chef de service ni le directeur. Le service crée la sortie au Stock (RG-14).

CREATE TABLE patrimoine.piece_maintenance (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    maintenance_id   bigint  NOT NULL REFERENCES patrimoine.maintenance (id),
    article_id       bigint  NOT NULL REFERENCES stock.article (id),
    quantite         integer NOT NULL CHECK (quantite > 0),
    quantite_servie  integer NOT NULL DEFAULT 0 CHECK (quantite_servie >= 0),
    statut           varchar(20) NOT NULL DEFAULT 'DEMANDEE' CHECK (statut IN ('DEMANDEE', 'SERVIE', 'REFUSEE')),
    magasin_id       bigint REFERENCES stock.magasin (id),
    traitee_par      bigint REFERENCES socle.utilisateur (id),
    traitee_le       timestamptz,
    motif_refus      varchar(500),
    cree_le          timestamptz NOT NULL DEFAULT now(),
    cree_par         bigint,
    modifie_le       timestamptz,
    modifie_par      bigint,
    version          integer NOT NULL DEFAULT 0,
    CONSTRAINT piece_servie_borne CHECK (quantite_servie <= quantite)
);
CREATE INDEX piece_maintenance_statut_idx ON patrimoine.piece_maintenance (statut);
