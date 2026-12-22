-- Module Évaluation du personnel (Orelus, 22 déc. 2026) : un module à part, avec les questions qu'un
-- directeur ou un chef de service pose à ses subordonnés. Décret du 17 mai 2005, art. 71 à 75.
CREATE SCHEMA IF NOT EXISTS evaluation;

ALTER TABLE socle.permission DROP CONSTRAINT permission_module_check;
ALTER TABLE socle.permission ADD CONSTRAINT permission_module_check
    CHECK (module IN ('SOCLE', 'AGREMENT', 'STOCK', 'VEHICULES', 'PATRIMOINE', 'RH', 'ARCHIVES', 'EVALUATION'));
ALTER TABLE socle.role DROP CONSTRAINT role_module_check;
ALTER TABLE socle.role ADD CONSTRAINT role_module_check
    CHECK (module IN ('SOCLE', 'AGREMENT', 'STOCK', 'VEHICULES', 'PATRIMOINE', 'RH', 'ARCHIVES', 'EVALUATION'));

-- Questionnaires -------------------------------------------------------------------------------
CREATE TABLE evaluation.questionnaire (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    intitule     varchar(150) NOT NULL,
    description  varchar(500),
    actif        boolean      NOT NULL DEFAULT true,
    cree_le      timestamptz  NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX questionnaire_intitule_uk ON evaluation.questionnaire (lower(intitule));

CREATE TABLE evaluation.question (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    questionnaire_id  bigint       NOT NULL REFERENCES evaluation.questionnaire (id) ON DELETE CASCADE,
    ordre             integer      NOT NULL,
    rubrique          varchar(20)  NOT NULL
                      CHECK (rubrique IN ('CONNAISSANCES', 'EFFICACITE', 'ORGANISATION', 'QUALITES', 'ENTRETIEN')),
    libelle           varchar(500) NOT NULL,
    type              varchar(10)  NOT NULL CHECK (type IN ('NOTE', 'TEXTE', 'OUI_NON')),
    repondant         varchar(10)  NOT NULL CHECK (repondant IN ('AGENT', 'SUPERIEUR', 'LES_DEUX')),
    obligatoire       boolean      NOT NULL DEFAULT true
);
CREATE INDEX question_questionnaire_idx ON evaluation.question (questionnaire_id, ordre);

-- Campagnes : une évaluation par an (art. 71) ----------------------------------------------------
CREATE TABLE evaluation.campagne (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    libelle            varchar(150) NOT NULL,
    exercice           integer      NOT NULL,
    questionnaire_id   bigint       NOT NULL REFERENCES evaluation.questionnaire (id),
    date_limite_agent  date         NOT NULL,
    date_fin           date         NOT NULL,
    statuts_emploi     varchar(100) NOT NULL,
    statut             varchar(10)  NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'OUVERTE', 'CLOSE')),
    ouverte_le         timestamptz,
    cree_le            timestamptz  NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer      NOT NULL DEFAULT 0,
    CHECK (date_fin >= date_limite_agent)
);

CREATE TABLE evaluation.evaluation (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    campagne_id        bigint      NOT NULL REFERENCES evaluation.campagne (id),
    exercice           integer     NOT NULL,
    agent_id           bigint      NOT NULL REFERENCES rh.agent (id),
    direction_id       bigint      NOT NULL REFERENCES socle.direction (id),
    evaluateur_id      bigint      REFERENCES socle.utilisateur (id),
    statut             varchar(12) NOT NULL
                       CHECK (statut IN ('A_REMPLIR', 'A_EVALUER', 'A_SIGNER', 'CLOTUREE')),
    agent_soumis_le    timestamptz,
    entretien_le       date,
    appreciation       varchar(4000),
    objectifs          varchar(4000),
    besoins_formation  varchar(4000),
    note_moyenne       numeric(3, 2) CHECK (note_moyenne BETWEEN 1 AND 5),
    evalue_le          timestamptz,
    signataire         varchar(300),
    code_signature     varchar(9),
    connaissance_le    timestamptz,
    connaissance_par   bigint      REFERENCES socle.utilisateur (id),
    signataire_agent   varchar(300),
    code_agent         varchar(9),
    observations_agent varchar(4000),
    mention_drh        varchar(500),
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer     NOT NULL DEFAULT 0,
    -- Un agent n'est évalué qu'une fois par exercice (art. 71), même si plusieurs campagnes sont ouvertes.
    CONSTRAINT evaluation_agent_exercice_uk UNIQUE (agent_id, exercice)
);
CREATE INDEX evaluation_campagne_idx ON evaluation.evaluation (campagne_id);
CREATE INDEX evaluation_evaluateur_idx ON evaluation.evaluation (evaluateur_id, statut);

-- Copie des questions au moment de l'ouverture : modifier un questionnaire ne change pas une
-- évaluation commencée. Une ligne porte la réponse de l'agent et celle de son supérieur.
CREATE TABLE evaluation.evaluation_question (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evaluation_id     bigint       NOT NULL REFERENCES evaluation.evaluation (id) ON DELETE CASCADE,
    ordre             integer      NOT NULL,
    rubrique          varchar(20)  NOT NULL
                      CHECK (rubrique IN ('CONNAISSANCES', 'EFFICACITE', 'ORGANISATION', 'QUALITES', 'ENTRETIEN')),
    libelle           varchar(500) NOT NULL,
    type              varchar(10)  NOT NULL CHECK (type IN ('NOTE', 'TEXTE', 'OUI_NON')),
    repondant         varchar(10)  NOT NULL CHECK (repondant IN ('AGENT', 'SUPERIEUR', 'LES_DEUX')),
    obligatoire       boolean      NOT NULL,
    propre            boolean      NOT NULL DEFAULT false,
    agent_valeur      smallint,
    agent_texte       varchar(4000),
    superieur_valeur  smallint,
    superieur_texte   varchar(4000)
);
CREATE INDEX evaluation_question_evaluation_idx ON evaluation.evaluation_question (evaluation_id, ordre);
COMMENT ON COLUMN evaluation.evaluation_question.propre IS 'Question ajoutée par le supérieur, hors du questionnaire de la DRH.';
COMMENT ON COLUMN evaluation.evaluation_question.agent_valeur IS 'Note de 1 à 5, ou 1 (oui) / 0 (non).';
