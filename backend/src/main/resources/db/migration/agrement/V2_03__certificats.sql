-- Certificats d'agrément, numérotation par année et impressions (CER-04, CER-07, CER-08, RG-09 à RG-12).

-- Numérotation : un compteur par année, verrouillé dans la transaction de génération. Une séquence
-- PostgreSQL ne convient pas : elle saute un numéro après un échec (section 8.2).
CREATE TABLE agrement.compteur_certificat (
    annee           integer PRIMARY KEY CHECK (annee BETWEEN 2000 AND 2999),
    dernier_rang    integer NOT NULL DEFAULT 0 CHECK (dernier_rang >= 0)
);

-- Le certificat garde une copie de ce qui a été imprimé (raison sociale, texte du modèle rempli,
-- signataire) : une réimpression reproduit exactement l'original, même si le modèle a changé depuis.
-- statut : VALIDE, SUSPENDU, RETIRE (suivent les décisions, D-26), ANNULE (erreur, motif obligatoire).
-- RG-12 : aucune date d'expiration.
CREATE TABLE agrement.certificat (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    numero               varchar(30) NOT NULL UNIQUE,
    annee                integer NOT NULL,
    rang                 integer NOT NULL CHECK (rang > 0),
    compagnie_id         bigint NOT NULL REFERENCES agrement.compagnie (id),
    decision_id          bigint NOT NULL REFERENCES agrement.decision_agrement (id),
    type_compagnie_id    bigint NOT NULL REFERENCES agrement.type_compagnie (id),
    modele_id            bigint NOT NULL REFERENCES agrement.modele_certificat (id),
    date_emission        date NOT NULL,
    raison_sociale       varchar(200)  NOT NULL,
    titre                varchar(200)  NOT NULL,
    texte                varchar(6000) NOT NULL,
    mention_bas          varchar(500),
    signataire_nom       varchar(150)  NOT NULL,
    signataire_fonction  varchar(150)  NOT NULL,
    statut               varchar(20) NOT NULL DEFAULT 'VALIDE'
                         CHECK (statut IN ('VALIDE', 'SUSPENDU', 'RETIRE', 'ANNULE')),
    motif_annulation     varchar(500),
    annule_le            timestamptz,
    annule_par           bigint,
    direction_id         bigint NOT NULL REFERENCES socle.direction (id),
    cree_le              timestamptz NOT NULL DEFAULT now(),
    cree_par             bigint,
    modifie_le           timestamptz,
    modifie_par          bigint,
    version              integer NOT NULL DEFAULT 0,
    CONSTRAINT certificat_rang_uk UNIQUE (annee, rang),
    CONSTRAINT certificat_annulation CHECK ((statut = 'ANNULE') = (motif_annulation IS NOT NULL))
);
-- Une approbation ne donne qu'un certificat en cours ; après annulation, un nouveau numéro est attribué.
CREATE UNIQUE INDEX certificat_un_par_decision ON agrement.certificat (decision_id) WHERE statut <> 'ANNULE';
CREATE INDEX certificat_compagnie_idx ON agrement.certificat (compagnie_id);
CREATE INDEX certificat_emission_idx ON agrement.certificat (date_emission);

-- Un certificat ne se supprime jamais, et ce qui a été imprimé ne change plus (RG-10, ENF).
CREATE FUNCTION agrement.certificat_proteger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.numero <> OLD.numero OR NEW.annee <> OLD.annee OR NEW.rang <> OLD.rang
           OR NEW.compagnie_id <> OLD.compagnie_id OR NEW.decision_id <> OLD.decision_id
           OR NEW.raison_sociale <> OLD.raison_sociale OR NEW.titre <> OLD.titre OR NEW.texte <> OLD.texte
           OR NEW.signataire_nom <> OLD.signataire_nom OR NEW.date_emission <> OLD.date_emission
           OR (OLD.statut = 'ANNULE' AND NEW.statut <> 'ANNULE') THEN
            RAISE EXCEPTION 'Le contenu d''un certificat délivré ne se modifie pas.';
        END IF;
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Un certificat ne se supprime pas.';
END $$;

CREATE TRIGGER certificat_protection
    BEFORE UPDATE OR DELETE ON agrement.certificat
    FOR EACH ROW EXECUTE FUNCTION agrement.certificat_proteger();
CREATE TRIGGER certificat_pas_de_vidage
    BEFORE TRUNCATE ON agrement.certificat
    FOR EACH STATEMENT EXECUTE FUNCTION agrement.interdire_modification();

-- Chaque impression (l'original puis chaque duplicata) est inscrite, avec l'empreinte du PDF remis.
CREATE TABLE agrement.impression (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    certificat_id     bigint NOT NULL REFERENCES agrement.certificat (id),
    nature            varchar(20) NOT NULL CHECK (nature IN ('ORIGINAL', 'DUPLICATA')),
    motif             varchar(500),
    empreinte_sha256  varchar(64) NOT NULL CHECK (length(empreinte_sha256) = 64),
    taille            integer NOT NULL,
    imprime_le        timestamptz NOT NULL DEFAULT now(),
    imprime_par       bigint,
    CONSTRAINT impression_motif CHECK (nature = 'ORIGINAL' OR motif IS NOT NULL)
);
CREATE INDEX impression_certificat_idx ON agrement.impression (certificat_id, imprime_le);

CREATE TRIGGER impression_ajout_seul
    BEFORE UPDATE OR DELETE ON agrement.impression
    FOR EACH ROW EXECUTE FUNCTION agrement.interdire_modification();
CREATE TRIGGER impression_pas_de_vidage
    BEFORE TRUNCATE ON agrement.impression
    FOR EACH STATEMENT EXECUTE FUNCTION agrement.interdire_modification();
