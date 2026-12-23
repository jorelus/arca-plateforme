-- Permis de conduire de ceux qui conduisent (Orelus, 23 déc. 2026) : alerte avant l'expiration.
CREATE TABLE vehicules.permis_chauffeur (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id        bigint NOT NULL UNIQUE,
    numero          varchar(50) NOT NULL,
    categorie       varchar(50),
    date_delivrance date,
    date_expiration date NOT NULL,
    observations    varchar(500),
    cree_le         timestamptz NOT NULL DEFAULT now(),
    cree_par        bigint,
    modifie_le      timestamptz,
    modifie_par     bigint,
    version         integer NOT NULL DEFAULT 0,
    CONSTRAINT permis_dates CHECK (date_delivrance IS NULL OR date_delivrance < date_expiration)
);
COMMENT ON COLUMN vehicules.permis_chauffeur.agent_id IS 'Agent (rh.agent), sans clé étrangère : V4 passe avant V6.';
