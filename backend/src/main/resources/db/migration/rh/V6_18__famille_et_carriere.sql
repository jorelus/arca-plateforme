-- Famille et carrière au dossier du personnel (Orelus, 22 déc. 2026).

-- Proches de l'agent : conjoint, enfants, parents ; à charge ou à prévenir en cas d'urgence.
CREATE TABLE rh.proche (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id        bigint       NOT NULL REFERENCES rh.agent (id),
    lien            varchar(20)  NOT NULL CHECK (lien IN ('CONJOINT', 'ENFANT', 'PERE', 'MERE', 'FRERE_SOEUR', 'AUTRE')),
    nom             varchar(100) NOT NULL,
    prenom          varchar(100) NOT NULL,
    sexe            varchar(1) CHECK (sexe IN ('F', 'M')),
    date_naissance  date,
    telephone       varchar(30),
    a_charge        boolean      NOT NULL DEFAULT false,
    a_prevenir      boolean      NOT NULL DEFAULT false,
    observations    varchar(300),
    cree_le         timestamptz  NOT NULL DEFAULT now(),
    cree_par        bigint,
    modifie_le      timestamptz,
    modifie_par     bigint,
    version         integer      NOT NULL DEFAULT 0,
    CHECK (NOT a_prevenir OR telephone IS NOT NULL)
);
CREATE INDEX proche_agent_idx ON rh.proche (agent_id);
COMMENT ON TABLE rh.proche IS 'Famille et personnes à prévenir : visible comme le reste du dossier (RG-20).';

-- Événements de carrière du décret du 17 mai 2005 : stage (art. 59 à 64), avancement (art. 74),
-- détachement (art. 127 à 134), mise en disponibilité (art. 135 à 143) et réintégration.
CREATE TABLE rh.evenement_carriere (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id              bigint      NOT NULL REFERENCES rh.agent (id),
    type                  varchar(20) NOT NULL CHECK (type IN ('PROLONGATION_STAGE', 'TITULARISATION', 'PROMOTION',
                                                               'DETACHEMENT', 'DISPONIBILITE', 'REINTEGRATION')),
    date_effet            date        NOT NULL,
    date_fin              date,
    motif_disponibilite   varchar(20) CHECK (motif_disponibilite IN ('CONVENANCES', 'FORMATION', 'DISCIPLINE',
                                                                     'DETENTION', 'SUITE_MALADIE')),
    poste                 varchar(150),
    grade                 varchar(100),
    organisme             varchar(200),
    acte                  varchar(150),
    observations          varchar(500),
    cree_le               timestamptz NOT NULL DEFAULT now(),
    cree_par              bigint,
    modifie_le            timestamptz,
    modifie_par           bigint,
    version               integer     NOT NULL DEFAULT 0,
    CHECK (date_fin IS NULL OR date_fin >= date_effet),
    CHECK ((type = 'DISPONIBILITE') = (motif_disponibilite IS NOT NULL))
);
CREATE INDEX evenement_carriere_agent_idx ON rh.evenement_carriere (agent_id, date_effet);
COMMENT ON COLUMN rh.evenement_carriere.organisme IS 'Administration d''accueil d''un détachement.';
COMMENT ON COLUMN rh.evenement_carriere.acte IS 'Référence de l''acte : lettre, arrêté, décision.';

-- Un gestionnaire RH demande aussi l'accord d'un responsable pour modifier un proche ou un événement.
ALTER TABLE rh.demande_modification
    ADD COLUMN proche_id    bigint REFERENCES rh.proche (id) ON DELETE CASCADE,
    ADD COLUMN evenement_id bigint REFERENCES rh.evenement_carriere (id) ON DELETE CASCADE,
    DROP CONSTRAINT demande_modification_nature_check,
    ADD CONSTRAINT demande_modification_nature_check CHECK (nature IN ('DOSSIER', 'PERIODE', 'PROCHE', 'EVENEMENT')),
    ADD CONSTRAINT demande_modification_objet_check CHECK ((nature <> 'PROCHE' OR proche_id IS NOT NULL)
                                                       AND (nature <> 'EVENEMENT' OR evenement_id IS NOT NULL));
