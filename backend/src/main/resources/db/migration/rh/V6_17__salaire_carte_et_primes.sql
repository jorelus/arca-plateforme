-- Rémunération au dossier du personnel (Orelus, 22 déc. 2026) : salaire mensuel, carte de débit et primes,
-- en gourdes.
-- Même confidentialité que le reste du dossier (RG-20) : l'agent lui-même et la DRH.
ALTER TABLE rh.agent ADD COLUMN salaire_mensuel numeric(14, 2)
    CHECK (salaire_mensuel IS NULL OR salaire_mensuel >= 0);
COMMENT ON COLUMN rh.agent.salaire_mensuel IS 'Salaire mensuel brut, en gourdes ; vide = non renseigné.';

CREATE TABLE rh.agent_prime (
    agent_id    bigint         NOT NULL REFERENCES rh.agent (id),
    position    integer        NOT NULL,
    libelle     varchar(100)   NOT NULL,
    montant     numeric(14, 2) NOT NULL CHECK (montant > 0),
    periodicite varchar(20)    NOT NULL CHECK (periodicite IN ('MENSUELLE', 'ANNUELLE', 'PONCTUELLE')),
    PRIMARY KEY (agent_id, position)
);
COMMENT ON TABLE rh.agent_prime IS 'Primes d''un agent, en gourdes, dans l''ordre de saisie.';

-- Carte de débit : la somme versée sur la carte s'ajoute au salaire. Le numéro est chiffré par
-- l'application (AES-256-GCM) ; ni code secret ni cryptogramme ne sont gardés.
ALTER TABLE rh.agent
    ADD COLUMN carte_numero_chiffre varchar(200),
    ADD COLUMN carte_banque_code varchar(20) REFERENCES rh.banque (code),
    ADD COLUMN carte_montant numeric(14, 2) CHECK (carte_montant IS NULL OR carte_montant >= 0);
COMMENT ON COLUMN rh.agent.carte_numero_chiffre IS 'Numéro de la carte de débit, chiffré.';
COMMENT ON COLUMN rh.agent.carte_montant IS 'Somme versée chaque mois sur la carte de débit, en plus du salaire, en gourdes.';
