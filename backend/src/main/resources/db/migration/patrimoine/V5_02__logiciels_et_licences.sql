-- Logiciels et licences (INF-03, RG-23) et alertes d'échéance (INF-04).
-- Les licences relèvent du service informatique (D-25). La clé d'activation n'est pas gardée ici :
-- seule une référence (contrat, facture, compte éditeur) l'est.

CREATE TABLE patrimoine.logiciel (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nom          varchar(150) NOT NULL,
    editeur      varchar(150),
    description  varchar(500),
    actif        boolean NOT NULL DEFAULT true,
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX logiciel_nom_uk ON patrimoine.logiciel (lower(nom));

CREATE TABLE patrimoine.licence (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    logiciel_id      bigint NOT NULL REFERENCES patrimoine.logiciel (id),
    reference        varchar(100),
    type_licence     varchar(20) NOT NULL CHECK (type_licence IN ('PERPETUELLE', 'ABONNEMENT')),
    postes           integer NOT NULL CHECK (postes > 0),
    date_achat       date,
    date_expiration  date,
    fournisseur      varchar(150),
    cout             numeric(14, 2) CHECK (cout >= 0),
    direction_id     bigint NOT NULL REFERENCES socle.direction (id),
    observations     varchar(500),
    active           boolean NOT NULL DEFAULT true,
    cree_le          timestamptz NOT NULL DEFAULT now(),
    cree_par         bigint,
    modifie_le       timestamptz,
    modifie_par      bigint,
    version          integer NOT NULL DEFAULT 0,
    CONSTRAINT licence_abonnement_expire CHECK (type_licence <> 'ABONNEMENT' OR date_expiration IS NOT NULL)
);
CREATE INDEX licence_logiciel_idx ON patrimoine.licence (logiciel_id);
COMMENT ON COLUMN patrimoine.licence.postes IS 'Postes achetés : les postes utilisés ne peuvent pas les dépasser (RG-23).';
COMMENT ON COLUMN patrimoine.licence.direction_id IS 'Service gestionnaire de la licence : borne les droits (RG-05).';

-- Postes utilisés : une licence est attribuée à un poste (bien informatique) ou à un agent (licence nominative).
CREATE TABLE patrimoine.attribution_licence (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    licence_id   bigint NOT NULL REFERENCES patrimoine.licence (id),
    bien_id      bigint REFERENCES patrimoine.bien (id),
    agent_id     bigint,
    date_debut   date NOT NULL,
    date_fin     date,
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0,
    CONSTRAINT attribution_licence_un_titulaire CHECK ((bien_id IS NULL) <> (agent_id IS NULL)),
    CONSTRAINT attribution_licence_dates CHECK (date_fin IS NULL OR date_fin >= date_debut)
);
CREATE UNIQUE INDEX attribution_licence_bien_uk ON patrimoine.attribution_licence (licence_id, bien_id)
    WHERE date_fin IS NULL AND bien_id IS NOT NULL;
CREATE UNIQUE INDEX attribution_licence_agent_uk ON patrimoine.attribution_licence (licence_id, agent_id)
    WHERE date_fin IS NULL AND agent_id IS NOT NULL;
COMMENT ON COLUMN patrimoine.attribution_licence.agent_id IS 'Dossier RH (rh.agent), sans clé étrangère : les V5 peuvent passer avant les V6.';

-- Alertes d'échéance déjà envoyées (INF-04) : une seule par objet et par échéance.
CREATE TABLE patrimoine.alerte_echeance (
    nature      varchar(20) NOT NULL CHECK (nature IN ('GARANTIE', 'LICENCE')),
    objet_id    bigint NOT NULL,
    echeance    date NOT NULL,
    envoyee_le  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (nature, objet_id, echeance)
);
