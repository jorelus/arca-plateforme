-- Postes prévus et demandes de poste (Orelus, 29 déc. 2026). Décret du 17 mai 2005 : tableau prévisionnel des
-- emplois (art. 87 et 88), liste des emplois vacants communiquée au personnel (art. 34), besoins en personnel
-- et disponibilités budgétaires transmis à l'OMRH (art. 55 et 56).

CREATE TABLE rh.poste_prevu (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    direction_id     bigint       NOT NULL REFERENCES socle.direction (id),
    intitule         varchar(150) NOT NULL,
    categorie        varchar(1) CHECK (categorie IN ('A', 'B', 'C', 'D')),
    profil           varchar(1000),
    nombre           integer      NOT NULL CHECK (nombre BETWEEN 0 AND 999),
    vacants_signales integer      NOT NULL DEFAULT 0,
    cree_le          timestamptz  NOT NULL DEFAULT now(),
    cree_par         bigint,
    modifie_le       timestamptz,
    modifie_par      bigint,
    version          integer      NOT NULL DEFAULT 0
);
CREATE INDEX poste_prevu_direction_idx ON rh.poste_prevu (direction_id);
COMMENT ON TABLE rh.poste_prevu IS 'Postes prévus par entité ; occupés et vacants se calculent d''après les dossiers.';
COMMENT ON COLUMN rh.poste_prevu.categorie IS 'Catégorie d''emploi du décret de 2005 (art. 89 à 94).';
COMMENT ON COLUMN rh.poste_prevu.vacants_signales IS 'Postes vacants déjà connus : au-delà, un poste s''est libéré et l''avis du matin part.';

-- Un même poste s'écrit parfois de plusieurs façons dans les dossiers (« Directeur », « Directrice ») : chacune compte.
CREATE TABLE rh.poste_intitule (
    poste_prevu_id bigint       NOT NULL REFERENCES rh.poste_prevu (id) ON DELETE CASCADE,
    direction_id   bigint       NOT NULL,
    intitule       varchar(150) NOT NULL,
    cle            varchar(150) NOT NULL,
    PRIMARY KEY (poste_prevu_id, cle),
    UNIQUE (direction_id, cle)
);
COMMENT ON COLUMN rh.poste_intitule.cle IS 'Intitulé sans accents, majuscules ni ponctuation, comparé au poste inscrit au dossier (IntitulePoste).';

CREATE TABLE rh.demande_poste (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    direction_id    bigint        NOT NULL REFERENCES socle.direction (id),
    nature          varchar(10)   NOT NULL CHECK (nature IN ('POURVOIR', 'CREER')),
    poste_prevu_id  bigint REFERENCES rh.poste_prevu (id) ON DELETE SET NULL,
    intitule        varchar(150)  NOT NULL,
    nombre          integer       NOT NULL CHECK (nombre BETWEEN 1 AND 99),
    motif           varchar(1000) NOT NULL,
    profil          varchar(1000) NOT NULL,
    etat            varchar(10)   NOT NULL DEFAULT 'DEMANDEE'
                    CHECK (etat IN ('DEMANDEE', 'VERIFIEE', 'ACCORDEE', 'REFUSEE', 'POURVUE')),
    demandee_par    bigint        NOT NULL REFERENCES socle.utilisateur (id),
    verifiee_par    bigint REFERENCES socle.utilisateur (id),
    verifiee_le     timestamptz,
    recrutement     varchar(10) CHECK (recrutement IN ('INTERNE', 'EXTERNE')),
    budget_prevu    boolean,
    avis_rh         varchar(500),
    reserve_par     bigint REFERENCES socle.utilisateur (id),
    decide_par      bigint REFERENCES socle.utilisateur (id),
    decide_le       timestamptz,
    decide_a        varchar(3) CHECK (decide_a IN ('DG', 'DGA')),
    motif_refus     varchar(500),
    motif_revision  varchar(500),
    omrh_le         date,
    omrh_reference  varchar(150),
    pourvue_le      timestamptz,
    cree_le         timestamptz   NOT NULL DEFAULT now(),
    cree_par        bigint,
    modifie_le      timestamptz,
    modifie_par     bigint,
    version         integer       NOT NULL DEFAULT 0,
    CHECK ((etat = 'REFUSEE') = (motif_refus IS NOT NULL)),
    CHECK (etat IN ('DEMANDEE', 'REFUSEE') OR (recrutement IS NOT NULL AND budget_prevu IS NOT NULL)),
    CHECK ((etat = 'POURVUE') = (pourvue_le IS NOT NULL))
);
CREATE INDEX demande_poste_direction_idx ON rh.demande_poste (direction_id, etat);
CREATE INDEX demande_poste_poste_idx ON rh.demande_poste (poste_prevu_id);
COMMENT ON COLUMN rh.demande_poste.decide_a IS 'Titre de la dernière décision ; vide si la RH a refusé avant.';
COMMENT ON COLUMN rh.demande_poste.omrh_le IS
    'Date d''envoi du besoin à l''OMRH, exigée avant un recrutement externe (décret de 2005, art. 55 ; arrêté du 2 avril 2013, art. 14).';

-- Personnes retenues : un agent ne pourvoit un même poste qu'une fois.
CREATE TABLE rh.demande_poste_agent (
    demande_id bigint NOT NULL REFERENCES rh.demande_poste (id) ON DELETE CASCADE,
    agent_id   bigint NOT NULL REFERENCES rh.agent (id),
    PRIMARY KEY (demande_id, agent_id)
);
CREATE INDEX demande_poste_agent_agent_idx ON rh.demande_poste_agent (agent_id);

-- Droits. La direction demande, la RH vérifie et tient le tableau, le DG ou le DGA décide.
INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_POSTE_CONSULTER', 'RH', 'Voir les postes prévus, occupés et vacants, et les demandes de poste', false),
    ('RH_POSTE_GERER',     'RH', 'Tenir le tableau des postes prévus', false),
    ('RH_POSTE_DEMANDER',  'RH', 'Demander de pourvoir ou de créer un poste', false),
    ('RH_POSTE_VERIFIER',  'RH', 'Vérifier une demande de poste (RH) et suivre le recrutement', false),
    ('RH_POSTE_DECIDER',   'RH', 'Décider d''une demande de poste (DG ou DGA)', true);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
    ON (p.code = 'RH_POSTE_CONSULTER' AND r.code IN ('CHEF_SERVICE', 'DIRECTEUR', 'GESTIONNAIRE_RH', 'CHEF_SERVICE_RH',
                                                     'DIRECTEUR_RH', 'DIRECTION_GENERALE', 'DGA'))
    OR (p.code IN ('RH_POSTE_GERER', 'RH_POSTE_VERIFIER') AND r.code IN ('CHEF_SERVICE_RH', 'DIRECTEUR_RH'))
    OR (p.code = 'RH_POSTE_DEMANDER' AND r.code IN ('DIRECTEUR', 'DIRECTEUR_RH'))
    OR (p.code = 'RH_POSTE_DECIDER' AND r.code IN ('DIRECTION_GENERALE', 'DGA'));

-- Liste de départ : les postes inscrits dans les dossiers, tous occupés. La RH la corrige ensuite.
CREATE FUNCTION pg_temp.cle_poste(texte text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
    SELECT trim(regexp_replace(lower(translate(texte,
        'ÀÂÄÁÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÇÑàâäáãéèêëíìîïóòôöõúùûüçñ',
        'AAAAAEEEEIIIIOOOOOUUUUCNaaaaaeeeeiiiiooooouuuucn')), '[^a-z0-9]+', ' ', 'g'))
$$;

INSERT INTO rh.poste_prevu (direction_id, intitule, nombre)
SELECT direction_id, min(trim(poste)), count(*)
FROM rh.agent
WHERE statut <> 'SORTI' AND pg_temp.cle_poste(poste) <> ''
GROUP BY direction_id, pg_temp.cle_poste(poste);

INSERT INTO rh.poste_intitule (poste_prevu_id, direction_id, intitule, cle)
SELECT id, direction_id, intitule, pg_temp.cle_poste(intitule) FROM rh.poste_prevu;
