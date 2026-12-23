-- Entretien dû au premier des deux, kilomètres ou mois (Orelus, 23 déc. 2026). Les valeurs de départ se règlent
-- dans les paramètres, et pour chaque véhicule. Une ligne d'un véhicule sans kilomètres ni mois : opération non suivie.
CREATE TABLE vehicules.intervalle_entretien (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id bigint REFERENCES vehicules.vehicule (id),
    operation   varchar(20) NOT NULL CHECK (operation IN ('VIDANGE', 'FREINS', 'PNEUS', 'BATTERIE')),
    kilometres  integer CHECK (kilometres BETWEEN 1 AND 500000),
    mois        integer CHECK (mois BETWEEN 1 AND 240),
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX intervalle_entretien_unique ON vehicules.intervalle_entretien (coalesce(vehicule_id, 0), operation);
COMMENT ON COLUMN vehicules.intervalle_entretien.vehicule_id IS 'Vide : valeur de tout le parc.';
INSERT INTO vehicules.intervalle_entretien (operation, kilometres, mois) VALUES
    ('VIDANGE', 5000, 6), ('FREINS', 20000, 12), ('PNEUS', 40000, 48), ('BATTERIE', NULL, 36);

ALTER TABLE vehicules.parametres ALTER COLUMN rappel_jours SET DEFAULT 15;
UPDATE vehicules.parametres SET rappel_jours = 15 WHERE rappel_jours = 14;

-- Problème signalé par celui qui utilise le véhicule : à entretenir sans attendre l'échéance.
CREATE TABLE vehicules.signalement_vehicule (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type        varchar(20) NOT NULL CHECK (type IN ('BRUIT', 'VOYANT', 'FUITE', 'FREINS', 'AUTRE')),
    description varchar(1000) NOT NULL,
    date_signalement date NOT NULL,
    suite       varchar(500),
    traite_le   date,
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0,
    CONSTRAINT signalement_traite CHECK ((traite_le IS NULL) = (suite IS NULL))
);
CREATE INDEX signalement_vehicule_idx ON vehicules.signalement_vehicule (vehicule_id, traite_le);

-- Consommation anormale : écart toléré, en pour cent, entre les derniers pleins et l'habitude du véhicule.
ALTER TABLE vehicules.parametres ADD COLUMN ecart_consommation integer NOT NULL DEFAULT 25 CHECK (ecart_consommation BETWEEN 5 AND 90);
