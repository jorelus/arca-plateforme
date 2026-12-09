-- Types de compagnie, modèles de certificat, paramètres du module, compagnies et décisions d'agrément.
-- Principes : la plateforme n'instruit pas les dossiers, elle enregistre une décision déjà prise
-- (section 4.4). Rien ne se supprime : une fiche saisie par erreur est annulée, jamais effacée.

-- CER-05 : assureur, réassureur, courtier, agent général ; modifiables sans toucher au code.
CREATE TABLE agrement.type_compagnie (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code         varchar(30)  NOT NULL UNIQUE,
    libelle      varchar(100) NOT NULL,
    actif        boolean NOT NULL DEFAULT true,
    cree_le      timestamptz NOT NULL DEFAULT now(),
    cree_par     bigint,
    modifie_le   timestamptz,
    modifie_par  bigint,
    version      integer NOT NULL DEFAULT 0
);

-- CER-05 : un modèle de certificat par type. Le texte contient des champs entre accolades
-- ({raison_sociale}, {numero}…) remplacés à la génération. Le certificat garde une copie du texte
-- produit : modifier un modèle ne change jamais un certificat déjà délivré.
CREATE TABLE agrement.modele_certificat (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type_compagnie_id  bigint NOT NULL REFERENCES agrement.type_compagnie (id),
    titre              varchar(200)  NOT NULL,
    texte              varchar(4000) NOT NULL,
    mention_bas        varchar(500),
    actif              boolean NOT NULL DEFAULT true,
    cree_le            timestamptz NOT NULL DEFAULT now(),
    cree_par           bigint,
    modifie_le         timestamptz,
    modifie_par        bigint,
    version            integer NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX modele_certificat_un_actif_par_type
    ON agrement.modele_certificat (type_compagnie_id) WHERE actif;

-- Paramètres du module (une seule ligne) : signataire (CER-06), seuil de ressemblance des noms
-- (D-27) et format du numéro (CER-04).
CREATE TABLE agrement.parametres (
    id                   smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    signataire_nom       varchar(150),
    signataire_fonction  varchar(150),
    seuil_similarite     numeric(3, 2) NOT NULL DEFAULT 0.50 CHECK (seuil_similarite > 0 AND seuil_similarite <= 1),
    format_numero        varchar(30)  NOT NULL DEFAULT '{AAAA}-{NNNN}',
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0
);
INSERT INTO agrement.parametres (id) VALUES (1);

-- Une compagnie agréée (ou en activité, reprise de SYSADEC).
-- statut : AGREEE, SUSPENDUE, RETIREE (D-26, le nom reste indisponible), ANNULEE (fiche saisie par erreur).
CREATE TABLE agrement.compagnie (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    raison_sociale       varchar(200) NOT NULL,
    nom_normalise        varchar(200) NOT NULL,
    sigle                varchar(30),
    type_compagnie_id    bigint NOT NULL REFERENCES agrement.type_compagnie (id),
    identifiant_legal    varchar(50),
    adresse              varchar(300),
    telephone            varchar(50),
    courriel             varchar(150),
    representant         varchar(150),
    sysadec_id           varchar(50) UNIQUE,
    statut               varchar(20) NOT NULL DEFAULT 'AGREEE'
                         CHECK (statut IN ('AGREEE', 'SUSPENDUE', 'RETIREE', 'ANNULEE')),
    fiche_controlee      boolean NOT NULL DEFAULT true,
    motif_annulation     varchar(500),
    direction_id         bigint NOT NULL REFERENCES socle.direction (id),
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0
);
COMMENT ON COLUMN agrement.compagnie.nom_normalise IS
    'Raison sociale en majuscules, sans accents, ponctuation ni forme juridique (D-27).';
COMMENT ON COLUMN agrement.compagnie.fiche_controlee IS
    'Faux pour une fiche reprise de SYSADEC que l''agent n''a pas encore contrôlée (section 4.4, reprise initiale).';
COMMENT ON COLUMN agrement.compagnie.direction_id IS
    'Direction en charge de l''agrément : borne les droits des agents (RG-05).';

-- RG-08 et D-26 : un nom normalisé n'appartient qu'à une fiche, même suspendue ou retirée.
-- Seule une fiche annulée (erreur de saisie) libère le nom. De même pour l'identifiant légal.
CREATE UNIQUE INDEX compagnie_nom_normalise_uk
    ON agrement.compagnie (nom_normalise) WHERE statut <> 'ANNULEE';
CREATE UNIQUE INDEX compagnie_identifiant_legal_uk
    ON agrement.compagnie (upper(identifiant_legal)) WHERE statut <> 'ANNULEE' AND identifiant_legal IS NOT NULL;
CREATE INDEX compagnie_type_idx ON agrement.compagnie (type_compagnie_id);

-- Décisions de l'administration (prises hors système) : approbation, suspension, levée de
-- suspension, retrait. Historique en ajout seul : une décision ne se modifie ni ne s'efface.
CREATE TABLE agrement.decision_agrement (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    compagnie_id     bigint NOT NULL REFERENCES agrement.compagnie (id),
    nature           varchar(20) NOT NULL
                     CHECK (nature IN ('APPROBATION', 'SUSPENSION', 'LEVEE_SUSPENSION', 'RETRAIT')),
    reference        varchar(100) NOT NULL,
    date_decision    date NOT NULL,
    observations     varchar(500),
    cree_le          timestamptz NOT NULL DEFAULT now(),
    cree_par         bigint
);
CREATE INDEX decision_agrement_compagnie_idx ON agrement.decision_agrement (compagnie_id, date_decision);

CREATE FUNCTION agrement.interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Cet enregistrement du registre des agréments ne se modifie ni ne se supprime.';
END $$;

CREATE TRIGGER decision_ajout_seul
    BEFORE UPDATE OR DELETE ON agrement.decision_agrement
    FOR EACH ROW EXECUTE FUNCTION agrement.interdire_modification();
CREATE TRIGGER decision_pas_de_vidage
    BEFORE TRUNCATE ON agrement.decision_agrement
    FOR EACH STATEMENT EXECUTE FUNCTION agrement.interdire_modification();
