-- Contrôle de l'état du véhicule au départ et au retour d'une mission (Orelus, 29 déc. 2026) : pneus, niveaux,
-- carrosserie, photos. Un contrôle enregistré ne change plus : il sert de preuve entre deux chauffeurs.
CREATE TABLE vehicules.controle_mission (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id  bigint NOT NULL REFERENCES vehicules.demande_vehicule (id),
    vehicule_id bigint NOT NULL REFERENCES vehicules.vehicule (id),
    moment      varchar(10) NOT NULL CHECK (moment IN ('DEPART', 'RETOUR')),
    fait_le     timestamptz NOT NULL,
    jauge       integer NOT NULL CHECK (jauge BETWEEN 0 AND 4),
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0,
    -- Le véhicule peut changer avant le départ : le contrôle du premier reste, le nouveau a le sien.
    CONSTRAINT controle_mission_unique UNIQUE (demande_id, vehicule_id, moment)
);
CREATE INDEX controle_mission_vehicule_idx ON vehicules.controle_mission (vehicule_id, id DESC);
COMMENT ON COLUMN vehicules.controle_mission.jauge IS 'Carburant ou charge, en quarts : 0 vide, 4 plein.';

CREATE TABLE vehicules.point_controle (
    controle_id    bigint NOT NULL REFERENCES vehicules.controle_mission (id),
    point          varchar(20) NOT NULL CHECK (point IN ('PNEUS', 'ROUE_SECOURS', 'HUILE', 'EAU', 'LIQUIDE_FREIN', 'FEUX',
                                                         'CARROSSERIE', 'VITRES', 'INTERIEUR', 'PAPIERS')),
    etat           varchar(15) NOT NULL CHECK (etat IN ('BON', 'A_SIGNALER', 'SANS_OBJET')),
    remarque       varchar(300),
    signalement_id bigint REFERENCES vehicules.signalement_vehicule (id),
    PRIMARY KEY (controle_id, point),
    CONSTRAINT point_controle_remarque CHECK (etat <> 'A_SIGNALER' OR remarque IS NOT NULL)
);
COMMENT ON COLUMN vehicules.point_controle.signalement_id IS 'Problème déjà connu de la logistique : le même signalement sert tant qu''il n''est pas traité.';

CREATE TABLE vehicules.photo_controle (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    controle_id bigint NOT NULL REFERENCES vehicules.controle_mission (id),
    nom         varchar(255) NOT NULL,
    type_mime   varchar(100) NOT NULL,
    taille      bigint NOT NULL,
    empreinte   varchar(64) NOT NULL,
    chemin      varchar(500) NOT NULL,
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0
);
CREATE INDEX photo_controle_idx ON vehicules.photo_controle (controle_id);

ALTER TABLE vehicules.etape_demande_vehicule DROP CONSTRAINT etape_demande_vehicule_nature_check;
ALTER TABLE vehicules.etape_demande_vehicule ADD CONSTRAINT etape_demande_vehicule_nature_check
    CHECK (nature IN ('SOUMISSION', 'MODIFICATION', 'VALIDATION_DIRECTEUR', 'VALIDATION_FINALE', 'REFUS', 'ATTRIBUTION',
                      'CONTROLE_DEPART', 'RETOUR', 'ANNULATION'));
