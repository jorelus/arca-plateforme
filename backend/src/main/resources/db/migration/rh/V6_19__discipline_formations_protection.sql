-- Discipline, formations suivies, assurance et retraite, prêts au dossier du personnel (Orelus, 22 déc. 2026).

-- Sanctions du décret du 17 mai 2005 (art. 188). L'avertissement n'est pas inscrit au dossier (art. 189) ;
-- la mise en disponibilité d'office est un événement de carrière (motif DISCIPLINE).
CREATE TABLE rh.sanction (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id          bigint       NOT NULL REFERENCES rh.agent (id),
    type              varchar(30)  NOT NULL CHECK (type IN ('BLAME', 'RETENUE_TRAITEMENT', 'SUSPENSION_SEMAINE',
                                                            'ABAISSEMENT_ECHELON', 'SUSPENSION_LONGUE',
                                                            'RETROGRADATION', 'REVOCATION', 'PREVUE_AU_CONTRAT')),
    date_decision     date         NOT NULL,
    date_notification date,
    motif             varchar(1000) NOT NULL,
    date_debut        date,
    date_fin          date,
    jours_retenus     integer CHECK (jours_retenus BETWEEN 1 AND 5),
    autorite          varchar(150),
    acte              varchar(150),
    recours           varchar(500),
    cree_le           timestamptz  NOT NULL DEFAULT now(),
    cree_par          bigint,
    modifie_le        timestamptz,
    modifie_par       bigint,
    version           integer      NOT NULL DEFAULT 0,
    CHECK (date_fin IS NULL OR date_fin >= date_debut),
    CHECK ((type = 'RETENUE_TRAITEMENT') = (jours_retenus IS NOT NULL))
);
CREATE INDEX sanction_agent_idx ON rh.sanction (agent_id, date_decision);
COMMENT ON COLUMN rh.sanction.jours_retenus IS 'Trentièmes de traitement retenus (art. 188).';
COMMENT ON COLUMN rh.sanction.recours IS 'Recours exercé et suite donnée (art. 202 à 206).';

CREATE TABLE rh.formation_suivie (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id           bigint       NOT NULL REFERENCES rh.agent (id),
    intitule           varchar(200) NOT NULL,
    organisme          varchar(200),
    lieu               varchar(150),
    date_debut         date         NOT NULL,
    date_fin           date,
    certificat_obtenu  boolean      NOT NULL DEFAULT false,
    certificat         varchar(200),
    observations       varchar(500),
    cree_le            timestamptz  NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer      NOT NULL DEFAULT 0,
    CHECK (date_fin IS NULL OR date_fin >= date_debut),
    CHECK (certificat_obtenu OR certificat IS NULL)
);
CREATE INDEX formation_suivie_agent_idx ON rh.formation_suivie (agent_id, date_debut);
COMMENT ON COLUMN rh.formation_suivie.certificat IS 'Intitulé ou référence du certificat obtenu.';

-- Une fiche par agent, tenue à part de rh.agent.
CREATE TABLE rh.protection_sociale (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id               bigint      NOT NULL UNIQUE REFERENCES rh.agent (id),
    assureur               varchar(150),
    numero_assurance       varchar(50),
    assurance_debut        date,
    assurance_fin          date,
    numero_pension         varchar(50),
    date_retraite_prevue   date,
    observations           varchar(500),
    cree_le                timestamptz NOT NULL DEFAULT now(),
    cree_par               bigint,
    modifie_le             timestamptz,
    modifie_par            bigint,
    version                integer     NOT NULL DEFAULT 0,
    CHECK (assurance_fin IS NULL OR assurance_debut IS NULL OR assurance_fin >= assurance_debut)
);
COMMENT ON COLUMN rh.protection_sociale.date_retraite_prevue IS
    'Date retenue par la RH ; vide : 58 ans, calculés d''après la date de naissance (décret du 9 octobre 2015, art. 4).';

-- Prêts de l'agent : à une banque (laquelle) ou internes, accordés par l'ARCA.
CREATE TABLE rh.pret (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id      bigint         NOT NULL REFERENCES rh.agent (id),
    type          varchar(10)    NOT NULL CHECK (type IN ('BANQUE', 'INTERNE')),
    banque_code   varchar(20) REFERENCES rh.banque (code),
    montant       numeric(12, 2) NOT NULL CHECK (montant > 0),
    date_pret     date,
    mensualite    numeric(12, 2) CHECK (mensualite > 0),
    date_fin      date,
    solde_releve  numeric(12, 2) CHECK (solde_releve >= 0),
    solde_au      date,
    rembourse_le  date,
    cree_le       timestamptz    NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer        NOT NULL DEFAULT 0,
    CHECK ((type = 'BANQUE') = (banque_code IS NOT NULL)),
    CHECK ((solde_releve IS NULL) = (solde_au IS NULL)),
    CHECK (rembourse_le IS NULL OR date_pret IS NULL OR rembourse_le >= date_pret)
);
CREATE INDEX pret_agent_idx ON rh.pret (agent_id);
COMMENT ON COLUMN rh.pret.montant IS 'Montant emprunté, en gourdes.';
COMMENT ON COLUMN rh.pret.solde_releve IS 'Solde donné par le prêteur à la date solde_au ; le solde du jour s''en déduit.';

ALTER TABLE rh.demande_modification
    ADD COLUMN sanction_id  bigint REFERENCES rh.sanction (id) ON DELETE CASCADE,
    ADD COLUMN pret_id      bigint REFERENCES rh.pret (id) ON DELETE CASCADE,
    ADD COLUMN formation_id bigint REFERENCES rh.formation_suivie (id) ON DELETE CASCADE,
    DROP CONSTRAINT demande_modification_nature_check,
    DROP CONSTRAINT demande_modification_objet_check,
    ADD CONSTRAINT demande_modification_nature_check CHECK (nature IN ('DOSSIER', 'PERIODE', 'PROCHE', 'EVENEMENT',
                                                                       'SANCTION', 'FORMATION', 'PROTECTION', 'PRET')),
    ADD CONSTRAINT demande_modification_objet_check CHECK ((nature <> 'PROCHE' OR proche_id IS NOT NULL)
                                                       AND (nature <> 'EVENEMENT' OR evenement_id IS NOT NULL)
                                                       AND (nature <> 'SANCTION' OR sanction_id IS NOT NULL)
                                                       AND (nature <> 'FORMATION' OR formation_id IS NOT NULL)
                                                       AND (nature <> 'PRET' OR pret_id IS NOT NULL));
