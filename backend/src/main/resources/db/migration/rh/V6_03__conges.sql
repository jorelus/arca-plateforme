-- Congés (RH-02, processus 4.7, RG-18, D-41). Tout est paramétrable : types de congé, jours fériés,
-- étapes du circuit d'avis, pour que le formulaire propre à l'ARCA puisse remplacer celui du MEF
-- sans développement.

CREATE TABLE rh.type_conge (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                 varchar(30)  NOT NULL UNIQUE,
    libelle              varchar(100) NOT NULL,
    decompte_solde       boolean NOT NULL DEFAULT false,
    jours_par_exercice   integer CHECK (jours_par_exercice IS NULL OR jours_par_exercice >= 0),
    justificatif_requis  boolean NOT NULL DEFAULT false,
    actif                boolean NOT NULL DEFAULT true,
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0,
    CHECK (NOT decompte_solde OR jours_par_exercice IS NOT NULL)
);
COMMENT ON COLUMN rh.type_conge.decompte_solde IS 'Le congé se déduit du solde de l''exercice (RG-18) : congé annuel.';
COMMENT ON COLUMN rh.type_conge.jours_par_exercice IS 'Jours ouvrables acquis par exercice (droit par défaut, ajustable agent par agent).';

-- Jours fériés : exclus du décompte des jours ouvrables. Les fêtes mobiles se saisissent chaque année.
CREATE TABLE rh.jour_ferie (
    id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    date      date NOT NULL UNIQUE,
    libelle   varchar(100) NOT NULL,
    cree_le   timestamptz NOT NULL DEFAULT now(),
    cree_par  bigint
);

-- Droit de l'agent pour un exercice et un type à solde ; créé au besoin avec le droit par défaut.
CREATE TABLE rh.solde_conge (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id       bigint NOT NULL REFERENCES rh.agent (id),
    type_conge_id  bigint NOT NULL REFERENCES rh.type_conge (id),
    exercice       integer NOT NULL,
    jours_acquis   integer NOT NULL CHECK (jours_acquis >= 0),
    jours_report   integer NOT NULL DEFAULT 0 CHECK (jours_report >= 0),
    observations   varchar(500),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    UNIQUE (agent_id, type_conge_id, exercice)
);
COMMENT ON COLUMN rh.solde_conge.exercice IS 'Année de début de l''exercice (2026 = exercice 2026-2027 si l''exercice ne suit pas l''année civile).';

-- Étapes du circuit, dans l'ordre. Une étape se passe quand le demandeur en est lui-même le titulaire.
CREATE TABLE rh.etape_circuit_conge (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ordre       integer NOT NULL UNIQUE,
    code        varchar(30)  NOT NULL UNIQUE,
    libelle     varchar(150) NOT NULL,
    nature      varchar(20)  NOT NULL CHECK (nature IN ('AVIS', 'CONTROLE', 'DECISION')),
    permission  varchar(60)  NOT NULL REFERENCES socle.permission (code),
    portee      varchar(20)  NOT NULL CHECK (portee IN ('SERVICE', 'DIRECTION', 'ARCA')),
    actif       boolean NOT NULL DEFAULT true,
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN rh.etape_circuit_conge.portee IS 'SERVICE : le service de l''agent ; DIRECTION : sa direction ou son unité ; ARCA : toute l''ARCA.';
COMMENT ON COLUMN rh.etape_circuit_conge.nature IS 'AVIS : favorable ou défavorable, le circuit continue ; CONTROLE : contrôle du solde et approbation RH ; DECISION : décision finale.';

CREATE TABLE rh.demande_conge (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id          bigint NOT NULL REFERENCES rh.agent (id),
    direction_id      bigint NOT NULL REFERENCES socle.direction (id),
    type_conge_id     bigint NOT NULL REFERENCES rh.type_conge (id),
    exercice          integer NOT NULL,
    date_debut        date NOT NULL,
    date_fin          date NOT NULL,
    date_reprise      date NOT NULL,
    jours_ouvrables   integer NOT NULL CHECK (jours_ouvrables > 0),
    motif             varchar(500),
    statut            varchar(20) NOT NULL CHECK (statut IN ('EN_COURS', 'ACCORDEE', 'REFUSEE', 'ANNULEE')),
    etape_ordre       integer,
    saisie_par        bigint NOT NULL REFERENCES socle.utilisateur (id),
    pour_le_compte    boolean NOT NULL DEFAULT false,
    piece_jointe_id   bigint REFERENCES rh.piece_jointe (id),
    derogation        varchar(500),
    soumise_le        timestamptz NOT NULL,
    decidee_le        timestamptz,
    cree_le           timestamptz NOT NULL DEFAULT now(),
    cree_par          bigint,
    modifie_le        timestamptz,
    modifie_par       bigint,
    version           integer NOT NULL DEFAULT 0,
    CHECK (date_fin >= date_debut)
);
CREATE INDEX demande_conge_agent_idx ON rh.demande_conge (agent_id, date_debut);
CREATE INDEX demande_conge_statut_idx ON rh.demande_conge (statut, etape_ordre);
COMMENT ON COLUMN rh.demande_conge.direction_id IS 'Entité de l''agent au moment de la demande : désigne les signataires des avis.';
COMMENT ON COLUMN rh.demande_conge.pour_le_compte IS 'Saisie par le chef de service ou la RH pour un agent sans compte ; formulaire papier signé joint.';
COMMENT ON COLUMN rh.demande_conge.derogation IS 'Motif de la dérogation RH quand la demande dépasse le solde (RG-18).';

-- Historique : soumission, avis, contrôle, décision, annulation, étapes passées.
CREATE TABLE rh.etape_demande_conge (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id   bigint NOT NULL REFERENCES rh.demande_conge (id),
    etape_code   varchar(30),
    nature       varchar(20) NOT NULL CHECK (nature IN ('SOUMISSION', 'AVIS', 'CONTROLE', 'DECISION', 'ETAPE_PASSEE', 'ANNULATION')),
    avis         varchar(20) CHECK (avis IN ('FAVORABLE', 'DEFAVORABLE')),
    auteur_id    bigint NOT NULL REFERENCES socle.utilisateur (id),
    date         timestamptz NOT NULL,
    commentaire  varchar(500)
);
CREATE INDEX etape_demande_conge_idx ON rh.etape_demande_conge (demande_id, date);
CREATE FUNCTION rh.etape_demande_conge_interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'L''historique d''une demande de congé est en ajout seul (%).', TG_OP;
END;
$$;
CREATE TRIGGER etape_demande_conge_ajout_seul
    BEFORE UPDATE OR DELETE ON rh.etape_demande_conge
    FOR EACH ROW EXECUTE FUNCTION rh.etape_demande_conge_interdire_modification();
CREATE TRIGGER etape_demande_conge_pas_de_vidage
    BEFORE TRUNCATE ON rh.etape_demande_conge
    FOR EACH STATEMENT EXECUTE FUNCTION rh.etape_demande_conge_interdire_modification();
