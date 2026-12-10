-- Dossiers du personnel (RH-01, RH-05). Tout employé de l'ARCA a un dossier, avec ou sans compte
-- sur la plateforme ; le dossier est relié au compte quand il en a un (un compte au plus par dossier).
-- Rien ne se supprime : un agent parti garde son dossier, au statut SORTI.

CREATE TABLE rh.agent (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    matricule            varchar(30)  NOT NULL UNIQUE,
    nom                  varchar(100) NOT NULL,
    prenom               varchar(100) NOT NULL,
    sexe                 varchar(1) CHECK (sexe IN ('F', 'M')),
    date_naissance       date,
    lieu_naissance       varchar(100),
    nif                  varchar(20),
    nin                  varchar(20),
    telephone            varchar(30),
    courriel             varchar(150),
    adresse              varchar(300),
    personne_a_prevenir  varchar(200),
    telephone_urgence    varchar(30),
    poste                varchar(150),
    direction_id         bigint NOT NULL REFERENCES socle.direction (id),
    statut_emploi        varchar(20) NOT NULL CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'AUTRE')),
    date_entree          date NOT NULL,
    statut               varchar(20) NOT NULL DEFAULT 'ACTIF' CHECK (statut IN ('ACTIF', 'DEPART_EN_COURS', 'SORTI')),
    date_depart          date,
    motif_depart         varchar(30) CHECK (motif_depart IN ('DEMISSION', 'RETRAITE', 'FIN_CONTRAT', 'REVOCATION',
                                                             'DECES', 'MUTATION_EXTERNE', 'AUTRE')),
    observations_depart  varchar(500),
    depart_cloture_le    timestamptz,
    depart_cloture_par   bigint REFERENCES socle.utilisateur (id),
    utilisateur_id       bigint UNIQUE REFERENCES socle.utilisateur (id),
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0,
    CONSTRAINT agent_depart_complet CHECK (statut = 'ACTIF' OR (date_depart IS NOT NULL AND motif_depart IS NOT NULL)),
    CONSTRAINT agent_sorti_cloture CHECK (statut <> 'SORTI' OR depart_cloture_le IS NOT NULL)
);
CREATE INDEX agent_direction_idx ON rh.agent (direction_id);
CREATE INDEX agent_nom_idx ON rh.agent (lower(nom), lower(prenom));
COMMENT ON TABLE rh.agent IS 'Dossier du personnel : visible seulement par l''agent lui-même et les gestionnaires RH (RG-20).';
COMMENT ON COLUMN rh.agent.direction_id IS 'Entité d''affectation (direction, unité, service ou section) : borne le cloisonnement.';
COMMENT ON COLUMN rh.agent.utilisateur_id IS 'Compte de la plateforme de l''agent, s''il en a un (RH-05).';

-- Carrière : périodes de service successives (état de carrière du formulaire de congé, ancienneté).
CREATE TABLE rh.periode_service (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id       bigint NOT NULL REFERENCES rh.agent (id),
    statut_emploi  varchar(20) NOT NULL CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'AUTRE')),
    date_debut     date NOT NULL,
    date_fin       date,
    poste          varchar(150),
    direction_id   bigint REFERENCES socle.direction (id),
    acte           varchar(150),
    observations   varchar(500),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    CHECK (date_fin IS NULL OR date_fin >= date_debut)
);
CREATE INDEX periode_service_agent_idx ON rh.periode_service (agent_id, date_debut);
COMMENT ON COLUMN rh.periode_service.acte IS 'Référence de l''acte : contrat, lettre de nomination, arrêté.';

-- Pièces du dossier : fichiers hors base (section 8.2), en base le chemin, la taille et l'empreinte.
CREATE TABLE rh.piece_jointe (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id          bigint NOT NULL REFERENCES rh.agent (id),
    categorie         varchar(20) NOT NULL CHECK (categorie IN ('IDENTITE', 'DIPLOME', 'CONTRAT', 'NOMINATION',
                                                                'EVALUATION', 'CONGE', 'AUTRE')),
    libelle           varchar(200) NOT NULL,
    nom_fichier       varchar(255) NOT NULL,
    type_mime         varchar(100) NOT NULL,
    taille            bigint NOT NULL CHECK (taille > 0),
    empreinte_sha256  varchar(64) NOT NULL,
    chemin            varchar(300) NOT NULL UNIQUE,
    retiree           boolean NOT NULL DEFAULT false,
    motif_retrait     varchar(500),
    cree_le           timestamptz NOT NULL DEFAULT now(),
    cree_par          bigint,
    modifie_le        timestamptz,
    modifie_par       bigint,
    version           integer NOT NULL DEFAULT 0
);
CREATE INDEX piece_jointe_agent_idx ON rh.piece_jointe (agent_id);
COMMENT ON COLUMN rh.piece_jointe.retiree IS 'Une pièce retirée ne s''affiche plus ; le fichier est gardé (traçabilité).';
