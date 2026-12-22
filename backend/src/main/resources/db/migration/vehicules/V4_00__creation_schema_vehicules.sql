-- Module Véhicules (dossier de conception : sections 4.6 et 5.4, D-33, D-45, D-46, D-48, D-49, D-51 à D-53,
-- RG-26, RG-29). Le parc est géré par un seul service, la logistique (Orelus, 22 déc. 2026).
CREATE SCHEMA IF NOT EXISTS vehicules;

-- Une seule ligne : le service qui gère le parc et les délais de rappel (D-49).
CREATE TABLE vehicules.parametres (
    id                      smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    service_gestionnaire_id bigint REFERENCES socle.direction (id),
    rappel_km               integer NOT NULL DEFAULT 500 CHECK (rappel_km BETWEEN 0 AND 10000),
    rappel_jours            integer NOT NULL DEFAULT 14 CHECK (rappel_jours BETWEEN 0 AND 180),
    echeance_jours          integer NOT NULL DEFAULT 30 CHECK (echeance_jours BETWEEN 0 AND 180),
    cree_le                 timestamptz NOT NULL DEFAULT now(),
    cree_par                bigint,
    modifie_le              timestamptz,
    modifie_par             bigint,
    version                 integer NOT NULL DEFAULT 0
);
INSERT INTO vehicules.parametres (id) VALUES (1);
COMMENT ON COLUMN vehicules.parametres.service_gestionnaire_id IS 'Service qui gère le parc : borne les droits (RG-05) et désigne le directeur qui valide en dernier (D-52).';
COMMENT ON COLUMN vehicules.parametres.rappel_km IS 'Rappel d''un entretien ou d''un remplacement à moins de N km (D-49).';
COMMENT ON COLUMN vehicules.parametres.rappel_jours IS 'Rappel d''un entretien ou d''un remplacement à moins de N jours (D-49).';
COMMENT ON COLUMN vehicules.parametres.echeance_jours IS 'Alerte avant l''échéance de l''assurance et des autres documents.';

-- Véhicules (VEH-01). Rien ne se supprime : un véhicule sorti du parc est réformé.
CREATE TABLE vehicules.vehicule (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    immatriculation    varchar(20)  NOT NULL,
    type               varchar(20)  NOT NULL
                       CHECK (type IN ('VOITURE', 'TOUT_TERRAIN', 'PICK_UP', 'MINIBUS', 'CAMION', 'MOTO', 'AUTRE')),
    marque             varchar(100) NOT NULL,
    modele             varchar(100) NOT NULL,
    annee              integer CHECK (annee BETWEEN 1950 AND 2100),
    couleur            varchar(50),
    numero_chassis     varchar(50),
    numero_moteur      varchar(50),
    carburant          varchar(20)  NOT NULL CHECK (carburant IN ('GAZOLINE', 'DIESEL', 'HYBRIDE', 'ELECTRIQUE')),
    places             integer CHECK (places BETWEEN 1 AND 100),
    kilometrage        integer NOT NULL DEFAULT 0 CHECK (kilometrage >= 0),
    date_acquisition   date,
    fournisseur        varchar(150),
    valeur_acquisition numeric(14, 2) CHECK (valeur_acquisition >= 0),
    statut             varchar(20)  NOT NULL DEFAULT 'EN_SERVICE'
                       CHECK (statut IN ('EN_SERVICE', 'EN_ENTRETIEN', 'HORS_SERVICE', 'REFORME')),
    observations       varchar(500),
    date_reforme       date,
    decision_reforme   varchar(150),
    motif_reforme      varchar(500),
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer NOT NULL DEFAULT 0,
    CONSTRAINT vehicule_reforme_complete CHECK (statut <> 'REFORME' OR (date_reforme IS NOT NULL AND decision_reforme IS NOT NULL))
);
CREATE UNIQUE INDEX vehicule_immatriculation_uk ON vehicules.vehicule (upper(immatriculation));
CREATE UNIQUE INDEX vehicule_chassis_uk ON vehicules.vehicule (upper(numero_chassis)) WHERE numero_chassis IS NOT NULL;

-- Affectations durables (VEH-02), à un agent ou à une entité. Les missions sont dans demande_vehicule.
CREATE TABLE vehicules.affectation_vehicule (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id        bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type_beneficiaire  varchar(10) NOT NULL CHECK (type_beneficiaire IN ('AGENT', 'DIRECTION')),
    agent_id           bigint,
    direction_id       bigint REFERENCES socle.direction (id),
    date_debut         date NOT NULL,
    date_fin           date,
    observations       varchar(500),
    observations_fin   varchar(500),
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer NOT NULL DEFAULT 0,
    CONSTRAINT affectation_vehicule_beneficiaire CHECK (
        (type_beneficiaire = 'AGENT' AND agent_id IS NOT NULL AND direction_id IS NULL)
     OR (type_beneficiaire = 'DIRECTION' AND direction_id IS NOT NULL AND agent_id IS NULL)),
    CONSTRAINT affectation_vehicule_dates CHECK (date_fin IS NULL OR date_fin >= date_debut)
);
COMMENT ON COLUMN vehicules.affectation_vehicule.agent_id IS
    'Dossier RH (rh.agent). Pas de clé étrangère : les migrations V4 passent avant celles du RH ; le service vérifie l''agent.';
CREATE UNIQUE INDEX affectation_vehicule_en_cours_uk ON vehicules.affectation_vehicule (vehicule_id) WHERE date_fin IS NULL;
CREATE INDEX affectation_vehicule_agent_idx ON vehicules.affectation_vehicule (agent_id) WHERE agent_id IS NOT NULL;

-- Demandes de véhicule pour une mission (VEH-09, D-51, D-52), puis attribution et retour.
CREATE TABLE vehicules.demande_vehicule (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    direction_id       bigint NOT NULL REFERENCES socle.direction (id),
    demandeur_id       bigint NOT NULL REFERENCES socle.utilisateur (id),
    motif              varchar(500) NOT NULL,
    destination        varchar(200) NOT NULL,
    depart             timestamptz NOT NULL,
    retour             timestamptz NOT NULL,
    passagers          integer NOT NULL CHECK (passagers BETWEEN 1 AND 100),
    avec_chauffeur     boolean NOT NULL,
    statut             varchar(20) NOT NULL
                       CHECK (statut IN ('SOUMISE', 'VALIDEE_DIRECTION', 'VALIDEE', 'ATTRIBUEE', 'CLOTUREE', 'REFUSEE', 'ANNULEE')),
    soumise_le         timestamptz NOT NULL,
    vehicule_id        bigint REFERENCES vehicules.vehicule (id),
    conducteur_id      bigint,
    kilometrage_depart integer CHECK (kilometrage_depart >= 0),
    kilometrage_retour integer CHECK (kilometrage_retour >= 0),
    retour_effectif    timestamptz,
    probleme           varchar(1000),
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer NOT NULL DEFAULT 0,
    CONSTRAINT demande_vehicule_dates CHECK (retour > depart),
    CONSTRAINT demande_vehicule_attribuee CHECK (statut NOT IN ('ATTRIBUEE', 'CLOTUREE') OR vehicule_id IS NOT NULL),
    CONSTRAINT demande_vehicule_cloturee CHECK (statut <> 'CLOTUREE' OR (retour_effectif IS NOT NULL AND kilometrage_retour IS NOT NULL))
);
COMMENT ON COLUMN vehicules.demande_vehicule.conducteur_id IS 'Dossier RH du chauffeur (rh.agent), sans clé étrangère.';
CREATE INDEX demande_vehicule_statut_idx ON vehicules.demande_vehicule (statut, depart);
CREATE INDEX demande_vehicule_vehicule_idx ON vehicules.demande_vehicule (vehicule_id, depart) WHERE vehicule_id IS NOT NULL;
CREATE INDEX demande_vehicule_demandeur_idx ON vehicules.demande_vehicule (demandeur_id, soumise_le DESC);

CREATE TABLE vehicules.etape_demande_vehicule (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id  bigint NOT NULL REFERENCES vehicules.demande_vehicule (id),
    nature      varchar(25) NOT NULL
                CHECK (nature IN ('SOUMISSION', 'MODIFICATION', 'VALIDATION_DIRECTEUR', 'VALIDATION_FINALE', 'REFUS',
                                  'ATTRIBUTION', 'RETOUR', 'ANNULATION')),
    auteur_id   bigint NOT NULL REFERENCES socle.utilisateur (id),
    date_etape  timestamptz NOT NULL,
    commentaire varchar(1000)
);
CREATE INDEX etape_demande_vehicule_idx ON vehicules.etape_demande_vehicule (demande_id, date_etape);

-- Relevés du compteur (VEH-08, D-48).
CREATE TABLE vehicules.releve_kilometrage (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id  bigint NOT NULL REFERENCES vehicules.vehicule (id),
    date_releve  date NOT NULL,
    kilometrage  integer NOT NULL CHECK (kilometrage >= 0),
    origine      varchar(20) NOT NULL CHECK (origine IN ('INITIAL', 'RELEVE', 'MISSION', 'ENTRETIEN', 'CORRECTION')),
    motif        varchar(500),
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0,
    CONSTRAINT releve_correction_motivee CHECK (origine <> 'CORRECTION' OR motif IS NOT NULL)
);
CREATE INDEX releve_kilometrage_vehicule_idx ON vehicules.releve_kilometrage (vehicule_id, date_releve DESC, id DESC);

-- Entretiens et réparations (VEH-04, D-45 : le garage fixe le prochain entretien).
CREATE TABLE vehicules.entretien_vehicule (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id          bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type                 varchar(20) NOT NULL CHECK (type IN ('VIDANGE', 'REVISION', 'REPARATION', 'AUTRE')),
    statut               varchar(20) NOT NULL CHECK (statut IN ('PLANIFIE', 'EN_COURS', 'TERMINE')),
    date_debut           date NOT NULL,
    date_fin_prevue      date,
    date_fin             date,
    garage               varchar(150),
    travaux              varchar(2000) NOT NULL,
    kilometrage          integer CHECK (kilometrage >= 0),
    cout                 numeric(14, 2) CHECK (cout >= 0),
    prochain_kilometrage integer CHECK (prochain_kilometrage >= 0),
    prochaine_date       date,
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0,
    CONSTRAINT entretien_dates CHECK ((date_fin IS NULL OR date_fin >= date_debut)
                                  AND (date_fin_prevue IS NULL OR date_fin_prevue >= date_debut)),
    CONSTRAINT entretien_termine CHECK ((statut = 'TERMINE') = (date_fin IS NOT NULL))
);
CREATE INDEX entretien_vehicule_idx ON vehicules.entretien_vehicule (vehicule_id, date_debut DESC);

-- Pièces du Stock pour un entretien : demandées par le gestionnaire du parc, servies par le magasinier,
-- comme pour les maintenances du Patrimoine (décision d'Orelus, 10 déc.).
CREATE TABLE vehicules.piece_entretien (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entretien_id     bigint  NOT NULL REFERENCES vehicules.entretien_vehicule (id),
    article_id       bigint  NOT NULL REFERENCES stock.article (id),
    quantite         integer NOT NULL CHECK (quantite > 0),
    quantite_servie  integer NOT NULL DEFAULT 0 CHECK (quantite_servie >= 0),
    statut           varchar(20) NOT NULL DEFAULT 'DEMANDEE' CHECK (statut IN ('DEMANDEE', 'SERVIE', 'REFUSEE')),
    magasin_id       bigint REFERENCES stock.magasin (id),
    traitee_par      bigint REFERENCES socle.utilisateur (id),
    traitee_le       timestamptz,
    motif_refus      varchar(500),
    cree_le          timestamptz NOT NULL DEFAULT now(),
    cree_par         bigint,
    modifie_le       timestamptz,
    modifie_par      bigint,
    version          integer NOT NULL DEFAULT 0,
    CONSTRAINT piece_entretien_borne CHECK (quantite_servie <= quantite)
);
CREATE INDEX piece_entretien_statut_idx ON vehicules.piece_entretien (statut);
CREATE INDEX piece_entretien_entretien_idx ON vehicules.piece_entretien (entretien_id);

-- Batteries et pneus (VEH-07, D-46).
CREATE TABLE vehicules.remplacement_piece (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id          bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type                 varchar(20) NOT NULL CHECK (type IN ('BATTERIE', 'PNEU')),
    position             varchar(20) CHECK (position IN ('AVANT_GAUCHE', 'AVANT_DROIT', 'ARRIERE_GAUCHE', 'ARRIERE_DROIT', 'SECOURS')),
    date_remplacement    date NOT NULL,
    kilometrage          integer CHECK (kilometrage >= 0),
    reference            varchar(100),
    fournisseur          varchar(150),
    cout                 numeric(14, 2) CHECK (cout >= 0),
    prochain_kilometrage integer CHECK (prochain_kilometrage >= 0),
    prochaine_date       date,
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0,
    CONSTRAINT remplacement_position CHECK ((type = 'PNEU') = (position IS NOT NULL))
);
CREATE INDEX remplacement_piece_vehicule_idx ON vehicules.remplacement_piece (vehicule_id, date_remplacement DESC);

-- Assurance et autres documents (VEH-05).
CREATE TABLE vehicules.document_vehicule (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id    bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type           varchar(20) NOT NULL CHECK (type IN ('ASSURANCE', 'IMMATRICULATION', 'INSPECTION', 'AUTRE')),
    numero         varchar(100),
    organisme      varchar(150),
    date_debut     date,
    date_echeance  date NOT NULL,
    montant        numeric(14, 2) CHECK (montant >= 0),
    observations   varchar(500),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    CONSTRAINT document_vehicule_dates CHECK (date_debut IS NULL OR date_echeance >= date_debut)
);
CREATE INDEX document_vehicule_idx ON vehicules.document_vehicule (vehicule_id, type, date_echeance DESC);

-- Dotation mensuelle de fiches de carburant par direction et par service (VEH-03, D-33).
CREATE TABLE vehicules.dotation_carburant (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    mois           date    NOT NULL CHECK (extract(day FROM mois) = 1),
    direction_id   bigint  NOT NULL REFERENCES socle.direction (id),
    nombre_fiches  integer NOT NULL CHECK (nombre_fiches > 0),
    date_remise    date,
    recu_par       varchar(150),
    observations   varchar(500),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    CONSTRAINT dotation_carburant_uk UNIQUE (mois, direction_id)
);

-- Bons de carburant des génératrices : gallons et montant (Orelus, 22 déc. 2026). La génératrice est
-- un bien du Patrimoine (catégorie GEN), pour ne pas la saisir deux fois.
CREATE TABLE vehicules.bon_carburant (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    numero            varchar(20) NOT NULL UNIQUE,
    bien_id           bigint NOT NULL,
    date_bon          date NOT NULL,
    carburant         varchar(20) NOT NULL CHECK (carburant IN ('GAZOLINE', 'DIESEL')),
    gallons           numeric(8, 2)  NOT NULL CHECK (gallons > 0),
    montant           numeric(14, 2) NOT NULL CHECK (montant > 0),
    station           varchar(150),
    retire_par        varchar(150),
    observations      varchar(500),
    statut            varchar(10) NOT NULL DEFAULT 'EMIS' CHECK (statut IN ('EMIS', 'ANNULE')),
    motif_annulation  varchar(500),
    cree_le           timestamptz NOT NULL DEFAULT now(),
    cree_par          bigint,
    modifie_le        timestamptz,
    modifie_par       bigint,
    version           integer NOT NULL DEFAULT 0,
    CONSTRAINT bon_annule_motive CHECK (statut <> 'ANNULE' OR motif_annulation IS NOT NULL)
);
COMMENT ON COLUMN vehicules.bon_carburant.bien_id IS
    'Génératrice (patrimoine.bien). Pas de clé étrangère : les migrations V4 passent avant celles du Patrimoine ; le service vérifie le bien.';
COMMENT ON COLUMN vehicules.bon_carburant.montant IS 'Montant total du bon, en gourdes (HTG).';
CREATE INDEX bon_carburant_bien_idx ON vehicules.bon_carburant (bien_id, date_bon DESC);
CREATE INDEX bon_carburant_date_idx ON vehicules.bon_carburant (date_bon DESC);

-- Numéros des bons : BC-<année>-<n° sur 4 chiffres>, sans trou.
CREATE TABLE vehicules.compteur_bon (
    annee    integer PRIMARY KEY,
    dernier  integer NOT NULL
);

-- Alertes déjà envoyées : une seule par échéance.
CREATE TABLE vehicules.alerte (
    nature      varchar(20) NOT NULL,
    objet_id    bigint      NOT NULL,
    repere      varchar(40) NOT NULL,
    envoyee_le  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (nature, objet_id, repere)
);
