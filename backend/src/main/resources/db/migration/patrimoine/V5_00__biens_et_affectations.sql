-- Module Patrimoine et équipements (dossier de conception : D-19, D-20, D-23 à D-25,
-- INF-01, INF-02, INF-07, INF-08, INF-11, RG-21 à RG-26).
CREATE SCHEMA IF NOT EXISTS patrimoine;

-- Catégories de biens (INF-11). Le domaine dit qui gère les biens de la catégorie (D-25) :
-- le service informatique pour le matériel informatique, la logistique pour le reste.
CREATE TABLE patrimoine.categorie (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                  varchar(10)  NOT NULL UNIQUE CHECK (code ~ '^[A-Z0-9]{2,10}$'),
    libelle               varchar(100) NOT NULL,
    domaine               varchar(20)  NOT NULL CHECK (domaine IN ('INFORMATIQUE', 'LOGISTIQUE')),
    champs_informatiques  boolean NOT NULL DEFAULT false,
    actif                 boolean NOT NULL DEFAULT true,
    cree_le               timestamptz NOT NULL DEFAULT now(),
    cree_par              bigint,
    modifie_le            timestamptz,
    modifie_par           bigint,
    version               integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN patrimoine.categorie.code IS 'Préfixe des numéros d''inventaire générés (ex. INF dans ARCA-INF-2026-0001).';
COMMENT ON COLUMN patrimoine.categorie.champs_informatiques IS 'Affiche les champs propres au matériel informatique (INF-11).';

-- Lieux où un bien peut se trouver ou être affecté (bureau, salle, entrepôt).
CREATE TABLE patrimoine.lieu (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    libelle       varchar(150) NOT NULL UNIQUE,
    batiment      varchar(100),
    etage         varchar(30),
    direction_id  bigint REFERENCES socle.direction (id),
    actif         boolean NOT NULL DEFAULT true,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN patrimoine.lieu.direction_id IS 'Entité qui occupe le lieu, facultative.';

-- Biens (INF-01). Un bien ne se supprime jamais : réformé, il reste à l'inventaire (INF-07).
CREATE TABLE patrimoine.bien (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    numero_inventaire      varchar(40)  NOT NULL,
    numero_repris          boolean      NOT NULL DEFAULT false,
    categorie_id           bigint       NOT NULL REFERENCES patrimoine.categorie (id),
    designation            varchar(150) NOT NULL,
    marque                 varchar(100),
    modele                 varchar(100),
    numero_serie           varchar(100),
    date_achat             date,
    fournisseur            varchar(150),
    valeur_achat           numeric(14, 2) CHECK (valeur_achat >= 0),
    fin_garantie           date,
    statut                 varchar(20)  NOT NULL DEFAULT 'EN_SERVICE'
                           CHECK (statut IN ('EN_SERVICE', 'EN_REPARATION', 'REFORME')),
    lieu_id                bigint REFERENCES patrimoine.lieu (id),
    direction_id           bigint       NOT NULL REFERENCES socle.direction (id),
    observations           varchar(500),
    -- Champs du matériel informatique (INF-11)
    nom_reseau             varchar(100),
    adresse_mac            varchar(30),
    systeme_exploitation   varchar(100),
    processeur             varchar(100),
    memoire                varchar(50),
    stockage               varchar(50),
    -- Réforme (INF-07, RG-24)
    date_reforme           date,
    decision_reforme       varchar(150),
    motif_reforme          varchar(500),
    cree_le                timestamptz NOT NULL DEFAULT now(),
    cree_par               bigint,
    modifie_le             timestamptz,
    modifie_par            bigint,
    version                integer NOT NULL DEFAULT 0,
    CONSTRAINT bien_reforme_complete CHECK (statut <> 'REFORME' OR (date_reforme IS NOT NULL AND decision_reforme IS NOT NULL))
);
-- RG-21 : numéro unique (sans égard à la casse) et jamais réattribué, puisqu'aucun bien ne se supprime.
CREATE UNIQUE INDEX bien_numero_uk ON patrimoine.bien (upper(numero_inventaire));
CREATE INDEX bien_categorie_idx ON patrimoine.bien (categorie_id);
CREATE INDEX bien_direction_idx ON patrimoine.bien (direction_id);
COMMENT ON COLUMN patrimoine.bien.numero_repris IS 'Vrai si le numéro vient d''un inventaire existant (conservé), faux s''il a été généré.';
COMMENT ON COLUMN patrimoine.bien.direction_id IS 'Service gestionnaire du bien : borne les droits du gestionnaire (RG-05).';

-- Compteur des numéros générés, par catégorie et par année : ARCA-<code>-<année>-<n° sur 4 chiffres>.
CREATE TABLE patrimoine.compteur_inventaire (
    categorie_id  bigint  NOT NULL REFERENCES patrimoine.categorie (id),
    annee         integer NOT NULL,
    dernier       integer NOT NULL,
    PRIMARY KEY (categorie_id, annee)
);

-- Affectations (INF-02, RG-22, RG-25) : à un agent, à une entité de l'organigramme ou à un lieu,
-- avec dates de début et de fin. L'historique est conservé.
CREATE TABLE patrimoine.affectation (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bien_id            bigint NOT NULL REFERENCES patrimoine.bien (id),
    type_beneficiaire  varchar(10) NOT NULL CHECK (type_beneficiaire IN ('AGENT', 'DIRECTION', 'LIEU')),
    agent_id           bigint,
    direction_id       bigint REFERENCES socle.direction (id),
    lieu_id            bigint REFERENCES patrimoine.lieu (id),
    date_debut         date NOT NULL,
    date_fin           date,
    observations       varchar(500),
    observations_fin   varchar(500),
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer NOT NULL DEFAULT 0,
    CONSTRAINT affectation_un_beneficiaire CHECK (
        (type_beneficiaire = 'AGENT' AND agent_id IS NOT NULL AND direction_id IS NULL AND lieu_id IS NULL)
     OR (type_beneficiaire = 'DIRECTION' AND direction_id IS NOT NULL AND agent_id IS NULL AND lieu_id IS NULL)
     OR (type_beneficiaire = 'LIEU' AND lieu_id IS NOT NULL AND agent_id IS NULL AND direction_id IS NULL)),
    CONSTRAINT affectation_dates CHECK (date_fin IS NULL OR date_fin >= date_debut)
);
COMMENT ON COLUMN patrimoine.affectation.agent_id IS
    'Dossier RH (rh.agent) du bénéficiaire. Pas de clé étrangère : les migrations V5 peuvent passer avant celles du RH ; le service vérifie l''agent.';
-- RG-22 : une seule affectation en cours par bien.
CREATE UNIQUE INDEX affectation_en_cours_uk ON patrimoine.affectation (bien_id) WHERE date_fin IS NULL;
CREATE INDEX affectation_agent_idx ON patrimoine.affectation (agent_id) WHERE agent_id IS NOT NULL;
CREATE INDEX affectation_direction_idx ON patrimoine.affectation (direction_id) WHERE direction_id IS NOT NULL;
