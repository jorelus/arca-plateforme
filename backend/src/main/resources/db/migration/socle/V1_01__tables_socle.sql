-- Modèle de données du socle (dossier de conception, annexe A).
-- Principes : rien ne se supprime physiquement (RG-06), dates en UTC (ENF-07),
-- colonnes de suivi cree_le / cree_par / modifie_le / modifie_par / version.

CREATE EXTENSION IF NOT EXISTS btree_gist;  -- contrainte d'exclusion sur utilisateur_role

-- A.2 Organigramme ------------------------------------------------------------
CREATE TABLE direction (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code            varchar(20)  NOT NULL UNIQUE,
    libelle         varchar(150) NOT NULL,
    sigle           varchar(20),
    type            varchar(20)  NOT NULL
                    CHECK (type IN ('DIRECTION_GENERALE', 'DIRECTION', 'SERVICE', 'UNITE')),
    parent_id       bigint REFERENCES direction (id),
    responsable_id  bigint,  -- clé étrangère ajoutée après la création de utilisateur
    actif           boolean NOT NULL DEFAULT true,
    date_debut      date    NOT NULL DEFAULT current_date,
    date_fin        date,
    cree_le         timestamptz NOT NULL DEFAULT now(),
    cree_par        bigint,
    modifie_le      timestamptz,
    modifie_par     bigint,
    version         integer NOT NULL DEFAULT 0,
    CONSTRAINT direction_dates CHECK (date_fin IS NULL OR date_fin >= date_debut),
    CONSTRAINT direction_racine CHECK ((type = 'DIRECTION_GENERALE') = (parent_id IS NULL))
);
CREATE INDEX direction_parent_idx ON direction (parent_id);
COMMENT ON TABLE direction IS 'Organigramme en arbre (au plus 4 niveaux). Une direction retirée reçoit une date_fin.';

-- A.3 Utilisateurs -------------------------------------------------------------
CREATE TABLE utilisateur (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    identifiant         varchar(50)  NOT NULL,
    source_auth         varchar(10)  NOT NULL DEFAULT 'LOCAL' CHECK (source_auth IN ('LOCAL', 'AD')),
    courriel            varchar(150),
    nom                 varchar(100) NOT NULL,
    prenom              varchar(100) NOT NULL,
    telephone           varchar(30),
    fonction            varchar(150),
    direction_id        bigint REFERENCES direction (id),
    statut              varchar(20)  NOT NULL DEFAULT 'ACTIF'
                        CHECK (statut IN ('ACTIF', 'SUSPENDU', 'DESACTIVE')),
    mot_de_passe_hash   varchar(255),
    doit_changer_mdp    boolean  NOT NULL DEFAULT true,
    tentatives_echouees smallint NOT NULL DEFAULT 0,
    verrouille_jusqua   timestamptz,
    ad_guid             uuid UNIQUE,
    totp_secret         varchar(255),          -- chiffré (AES-GCM), jamais en clair
    totp_actif          boolean NOT NULL DEFAULT false,
    totp_dernier_pas    bigint,                -- dernier pas TOTP accepté (anti-rejeu)
    derniere_connexion  timestamptz,
    cree_le             timestamptz NOT NULL DEFAULT now(),
    cree_par            bigint,
    modifie_le          timestamptz,
    modifie_par         bigint,
    version             integer NOT NULL DEFAULT 0,
    -- RG-02 : un compte LOCAL a un mot de passe ; un compte AD a un identifiant AD. Jamais les deux.
    CONSTRAINT utilisateur_source_auth CHECK (
        (source_auth = 'LOCAL' AND mot_de_passe_hash IS NOT NULL AND ad_guid IS NULL)
     OR (source_auth = 'AD'    AND ad_guid IS NOT NULL AND mot_de_passe_hash IS NULL)),
    CONSTRAINT utilisateur_totp CHECK (NOT totp_actif OR totp_secret IS NOT NULL)
);
CREATE UNIQUE INDEX utilisateur_identifiant_uk ON utilisateur (lower(identifiant));
CREATE UNIQUE INDEX utilisateur_courriel_uk ON utilisateur (lower(courriel)) WHERE courriel IS NOT NULL;
CREATE INDEX utilisateur_direction_idx ON utilisateur (direction_id);

ALTER TABLE direction
    ADD CONSTRAINT direction_responsable_fk FOREIGN KEY (responsable_id) REFERENCES utilisateur (id);

-- A.4 Rôles et permissions -----------------------------------------------------
CREATE TABLE permission (
    id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code      varchar(80)  NOT NULL UNIQUE,
    module    varchar(20)  NOT NULL
              CHECK (module IN ('SOCLE', 'AGREMENT', 'STOCK', 'VEHICULES', 'PATRIMOINE', 'RH', 'ARCHIVES')),
    libelle   varchar(200) NOT NULL,
    sensible  boolean NOT NULL DEFAULT false
);
COMMENT ON TABLE permission IS 'Liste fixée par le code (forme MODULE_RESSOURCE_ACTION), chargée par migration.';

CREATE TABLE role (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code         varchar(50)  NOT NULL UNIQUE,
    libelle      varchar(150) NOT NULL,
    description  varchar(500),
    module       varchar(20)  NOT NULL
                 CHECK (module IN ('SOCLE', 'AGREMENT', 'STOCK', 'VEHICULES', 'PATRIMOINE', 'RH', 'ARCHIVES')),
    systeme      boolean NOT NULL DEFAULT false,
    exige_2fa    boolean NOT NULL DEFAULT false,  -- D-18 : code à 6 chiffres pour les administrateurs
    actif        boolean NOT NULL DEFAULT true,
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0
);

CREATE TABLE role_permission (
    role_id        bigint NOT NULL REFERENCES role (id),
    permission_id  bigint NOT NULL REFERENCES permission (id),
    PRIMARY KEY (role_id, permission_id)
);

-- A.5 Attribution d'un rôle, avec portée et période ---------------------------
CREATE TABLE utilisateur_role (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    utilisateur_id         bigint  NOT NULL REFERENCES utilisateur (id),
    role_id                bigint  NOT NULL REFERENCES role (id),
    direction_id           bigint REFERENCES direction (id),  -- vide = toute l'ARCA
    inclut_sous_directions boolean NOT NULL DEFAULT true,
    date_debut             date    NOT NULL DEFAULT current_date,
    date_fin               date,
    attribue_par           bigint REFERENCES utilisateur (id),
    motif                  varchar(255),
    cree_le                timestamptz NOT NULL DEFAULT now(),
    cree_par               bigint,
    modifie_le             timestamptz,
    modifie_par            bigint,
    version                integer NOT NULL DEFAULT 0,
    CONSTRAINT utilisateur_role_dates CHECK (date_fin IS NULL OR date_fin >= date_debut),
    -- RG-04 : pas deux fois le même rôle, sur la même portée, pour des périodes qui se chevauchent.
    CONSTRAINT utilisateur_role_sans_chevauchement EXCLUDE USING gist (
        utilisateur_id WITH =,
        role_id WITH =,
        (coalesce(direction_id, 0)) WITH =,
        daterange(date_debut, date_fin, '[]') WITH &&)
);
CREATE INDEX utilisateur_role_utilisateur_idx ON utilisateur_role (utilisateur_id);

-- A.7 Journal d'audit, en ajout seul, partitionné par mois --------------------
CREATE TABLE journal_audit (
    id                bigint GENERATED ALWAYS AS IDENTITY,
    horodatage        timestamptz NOT NULL DEFAULT now(),
    utilisateur_id    bigint,          -- pas de clé étrangère : le journal ne doit jamais bloquer
    identifiant_saisi varchar(50),
    adresse_ip        inet,
    agent_navigateur  varchar(255),
    module            varchar(20)  NOT NULL,
    action            varchar(30)  NOT NULL
                      CHECK (action IN ('CONNEXION', 'ECHEC_CONNEXION', 'DECONNEXION', 'CREATION',
                                        'MODIFICATION', 'DESACTIVATION', 'ATTRIBUTION_ROLE',
                                        'RETRAIT_ROLE', 'CONSULTATION_SENSIBLE', 'EXPORT',
                                        'IMPRESSION', 'REIMPRESSION', 'ANNULATION')),
    entite_type       varchar(60),
    entite_id         varchar(60),
    resume            varchar(500) NOT NULL,
    valeurs_avant     jsonb,
    valeurs_apres     jsonb,
    resultat          varchar(10)  NOT NULL CHECK (resultat IN ('SUCCES', 'ECHEC')),
    id_correlation    uuid,
    PRIMARY KEY (id, horodatage)
) PARTITION BY RANGE (horodatage);
COMMENT ON TABLE journal_audit IS 'Journal d''audit en ajout seul (RG-07), conservé 10 ans (D-15).';

CREATE TABLE journal_audit_defaut PARTITION OF journal_audit DEFAULT;

-- Crée la partition mensuelle d'un mois donné si elle n'existe pas.
-- SECURITY DEFINER : le compte applicatif, qui n'est pas propriétaire des tables, peut l'appeler.
CREATE FUNCTION creer_partition_audit(mois date) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = socle, pg_temp AS $$
DECLARE
    debut date := date_trunc('month', mois)::date;
    nom   text := 'journal_audit_' || to_char(debut, 'YYYY_MM');
BEGIN
    IF to_regclass('socle.' || nom) IS NULL THEN
        EXECUTE format('CREATE TABLE socle.%I PARTITION OF socle.journal_audit FOR VALUES FROM (%L) TO (%L)',
                       nom, debut, (debut + interval '1 month')::date);
    END IF;
END;
$$;

SELECT creer_partition_audit((date_trunc('month', now()) + make_interval(months => m))::date)
FROM generate_series(0, 3) AS m;

CREATE INDEX journal_audit_horodatage_idx ON journal_audit (horodatage);
CREATE INDEX journal_audit_utilisateur_idx ON journal_audit (utilisateur_id, horodatage);
CREATE INDEX journal_audit_entite_idx ON journal_audit (entite_type, entite_id);

-- RG-07 : une ligne du journal ne se modifie ni ne se supprime.
CREATE FUNCTION journal_audit_interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Le journal d''audit est en ajout seul : % interdit', TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER journal_audit_ajout_seul
    BEFORE UPDATE OR DELETE ON journal_audit
    FOR EACH ROW EXECUTE FUNCTION journal_audit_interdire_modification();

CREATE TRIGGER journal_audit_sans_troncature
    BEFORE TRUNCATE ON journal_audit
    FOR EACH STATEMENT EXECUTE FUNCTION journal_audit_interdire_modification();

-- Notifications dans l'application (D-17) -------------------------------------
CREATE TABLE notification (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    destinataire_id bigint       NOT NULL REFERENCES utilisateur (id),
    module          varchar(20)  NOT NULL,
    type            varchar(50)  NOT NULL,
    titre           varchar(150) NOT NULL,
    message         varchar(500),
    lien            varchar(255),
    lue_le          timestamptz,
    cree_le         timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX notification_non_lues_idx ON notification (destinataire_id, cree_le DESC) WHERE lue_le IS NULL;
