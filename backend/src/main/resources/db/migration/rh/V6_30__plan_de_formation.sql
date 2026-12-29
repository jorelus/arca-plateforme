-- Plan de formation du personnel (Orelus, 29 déc. 2026). Décret du 17 mai 2005 : plan de formation et de
-- perfectionnement périodique, établi en collaboration avec l'OMRH (art. 42 et 45) ; formation pour les besoins du
-- service (art. 111 à 115) ; besoins relevés par l'évaluation (art. 73).

CREATE TABLE rh.plan_formation (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercice       integer     NOT NULL UNIQUE,
    etat           varchar(11) NOT NULL DEFAULT 'PREPARATION' CHECK (etat IN ('PREPARATION', 'SOUMIS', 'APPROUVE')),
    soumis_par     bigint REFERENCES socle.utilisateur (id),
    soumis_le      timestamptz,
    reserve_par    bigint REFERENCES socle.utilisateur (id),
    decide_par     bigint REFERENCES socle.utilisateur (id),
    decide_le      timestamptz,
    decide_a       varchar(3) CHECK (decide_a IN ('DG', 'DGA')),
    motif_renvoi   varchar(500),
    omrh_le        date,
    omrh_reference varchar(150),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer     NOT NULL DEFAULT 0
);
COMMENT ON TABLE rh.plan_formation IS 'Un plan par exercice fiscal ; ses formations sont dans rh.formation_prevue.';
COMMENT ON COLUMN rh.plan_formation.exercice IS 'Année où commence l''exercice : 2026 pour 2026-2027.';
COMMENT ON COLUMN rh.plan_formation.motif_renvoi IS 'Pourquoi le DG ou le DGA a renvoyé le plan à la RH ; vide après une approbation.';

CREATE TABLE rh.formation_prevue (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_id       bigint        NOT NULL REFERENCES rh.plan_formation (id),
    direction_id  bigint        NOT NULL REFERENCES socle.direction (id),
    intitule      varchar(200)  NOT NULL,
    objectif      varchar(1000) NOT NULL,
    nature        varchar(16)   NOT NULL CHECK (nature IN ('FORMATION', 'PERFECTIONNEMENT')),
    etranger      boolean       NOT NULL DEFAULT false,
    organisme     varchar(200),
    lieu          varchar(150),
    trimestre     smallint      NOT NULL CHECK (trimestre BETWEEN 1 AND 4),
    date_debut    date,
    date_fin      date,
    nombre        integer       NOT NULL CHECK (nombre BETWEEN 1 AND 999),
    cout          numeric(14, 2) CHECK (cout >= 0),
    etat          varchar(10)   NOT NULL DEFAULT 'PROPOSEE'
                  CHECK (etat IN ('PROPOSEE', 'RETENUE', 'ECARTEE', 'APPROUVEE', 'REALISEE', 'ANNULEE')),
    proposee_par  bigint        NOT NULL REFERENCES socle.utilisateur (id),
    motif         varchar(500),
    approuvee_le  timestamptz,
    approuvee_a   varchar(3) CHECK (approuvee_a IN ('DG', 'DGA')),
    cree_le       timestamptz   NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer       NOT NULL DEFAULT 0,
    CHECK ((date_debut IS NULL) = (date_fin IS NULL) AND date_fin >= date_debut),
    CHECK ((etat IN ('ECARTEE', 'ANNULEE')) = (motif IS NOT NULL)),
    CHECK ((etat IN ('APPROUVEE', 'REALISEE', 'ANNULEE')) = (approuvee_le IS NOT NULL)),
    CHECK ((approuvee_le IS NULL) = (approuvee_a IS NULL))
);
CREATE INDEX formation_prevue_plan_idx ON rh.formation_prevue (plan_id);
CREATE INDEX formation_prevue_direction_idx ON rh.formation_prevue (direction_id);
COMMENT ON COLUMN rh.formation_prevue.trimestre IS 'Trimestre de l''exercice (1 = octobre à décembre) ; les dates exactes viennent ensuite.';
COMMENT ON COLUMN rh.formation_prevue.cout IS 'Coût total estimé, en gourdes ; exigé avant de soumettre le plan.';
COMMENT ON COLUMN rh.formation_prevue.motif IS 'Pourquoi la RH a écarté la formation, ou la Direction générale l''a annulée.';

-- Agents désignés ; « present » se remplit quand la formation est réalisée.
CREATE TABLE rh.formation_prevue_agent (
    formation_id bigint NOT NULL REFERENCES rh.formation_prevue (id) ON DELETE CASCADE,
    agent_id     bigint NOT NULL REFERENCES rh.agent (id),
    present      boolean,
    PRIMARY KEY (formation_id, agent_id)
);
CREATE INDEX formation_prevue_agent_agent_idx ON rh.formation_prevue_agent (agent_id);

-- Droits. La direction propose, la RH compose le plan, le DG ou le DGA l'approuve.
INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_FORMATION_CONSULTER', 'RH', 'Voir le plan de formation', false),
    ('RH_FORMATION_PROPOSER',  'RH', 'Proposer une formation pour le plan', false),
    ('RH_FORMATION_GERER',     'RH', 'Composer le plan de formation et suivre sa réalisation (RH)', false),
    ('RH_FORMATION_DECIDER',   'RH', 'Approuver le plan de formation (DG ou DGA)', true);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
    ON (p.code = 'RH_FORMATION_CONSULTER' AND r.code IN ('CHEF_SERVICE', 'DIRECTEUR', 'GESTIONNAIRE_RH', 'CHEF_SERVICE_RH',
                                                         'DIRECTEUR_RH', 'DIRECTION_GENERALE', 'DGA'))
    OR (p.code = 'RH_FORMATION_PROPOSER' AND r.code IN ('DIRECTEUR', 'CHEF_SERVICE_RH', 'DIRECTEUR_RH'))
    OR (p.code = 'RH_FORMATION_GERER' AND r.code IN ('CHEF_SERVICE_RH', 'DIRECTEUR_RH'))
    OR (p.code = 'RH_FORMATION_DECIDER' AND r.code IN ('DIRECTION_GENERALE', 'DGA'));
