-- Reprise des compagnies depuis SYSADEC (CER-01, section 8.4) : l'API REST de SYSADEC est lue chaque
-- nuit, en lecture seule. Rien n'est écrit dans le registre sans l'accord d'un agent habilité : chaque
-- nouveauté ou changement devient un écart à accepter ou à rejeter.

CREATE TABLE agrement.import_sysadec (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source        varchar(200) NOT NULL,
    debut         timestamptz NOT NULL DEFAULT now(),
    fin           timestamptz,
    statut        varchar(20) NOT NULL DEFAULT 'EN_COURS' CHECK (statut IN ('EN_COURS', 'REUSSI', 'ECHEC')),
    lues          integer NOT NULL DEFAULT 0,
    nouveautes    integer NOT NULL DEFAULT 0,
    changements   integer NOT NULL DEFAULT 0,
    disparues     integer NOT NULL DEFAULT 0,
    message       varchar(1000),
    lance_par     bigint
);
COMMENT ON COLUMN agrement.import_sysadec.lance_par IS 'Vide pour l''import automatique de la nuit.';
CREATE INDEX import_sysadec_debut_idx ON agrement.import_sysadec (debut DESC);

-- nature : NOUVELLE (compagnie inconnue du registre), CHANGEMENT (nom, sigle, coordonnées…),
-- DISPARUE (absente de SYSADEC ou inactive : à examiner, jamais de retrait automatique).
CREATE TABLE agrement.ecart_sysadec (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    import_id        bigint NOT NULL REFERENCES agrement.import_sysadec (id),
    sysadec_id       varchar(50) NOT NULL,
    nature           varchar(20) NOT NULL CHECK (nature IN ('NOUVELLE', 'CHANGEMENT', 'DISPARUE')),
    compagnie_id     bigint REFERENCES agrement.compagnie (id),
    donnees          jsonb NOT NULL,
    differences      jsonb,
    statut           varchar(20) NOT NULL DEFAULT 'EN_ATTENTE'
                     CHECK (statut IN ('EN_ATTENTE', 'ACCEPTE', 'REJETE', 'DEPASSE')),
    motif            varchar(500),
    detecte_le       timestamptz NOT NULL DEFAULT now(),
    traite_le        timestamptz,
    traite_par       bigint,
    version          integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN agrement.ecart_sysadec.statut IS
    'DEPASSE : remplacé par un écart plus récent sur la même compagnie, ou devenu sans objet.';
-- Un seul écart en attente par compagnie SYSADEC : un nouvel import met à jour l'écart en attente.
CREATE UNIQUE INDEX ecart_sysadec_un_en_attente ON agrement.ecart_sysadec (sysadec_id) WHERE statut = 'EN_ATTENTE';
CREATE INDEX ecart_sysadec_statut_idx ON agrement.ecart_sysadec (statut, detecte_le);
