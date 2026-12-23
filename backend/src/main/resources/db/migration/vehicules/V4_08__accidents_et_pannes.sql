-- Accidents et pannes (Orelus, 23 déc. 2026) : date, chauffeur, dégâts, photos, déclaration à l'assurance, coût.
CREATE TABLE vehicules.incident_vehicule (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id   bigint NOT NULL REFERENCES vehicules.vehicule (id),
    type          varchar(20) NOT NULL CHECK (type IN ('ACCIDENT', 'PANNE')),
    date_incident date NOT NULL,
    lieu          varchar(200),
    conducteur_id bigint,
    conducteur_nom varchar(150),
    circonstances varchar(2000) NOT NULL,
    degats        varchar(2000),
    tiers         varchar(500),
    assurance     varchar(20) CHECK (assurance IN ('A_DECLARER', 'DECLAREE', 'SANS_OBJET')),
    declaree_le   date,
    reference_assurance varchar(100),
    indemnite     numeric(14, 2) CHECK (indemnite >= 0),
    cout          numeric(14, 2) CHECK (cout >= 0),
    entretien_id  bigint REFERENCES vehicules.entretien_vehicule (id) ON DELETE SET NULL,
    suite         varchar(1000),
    clos_le       date,
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0,
    CONSTRAINT incident_assurance CHECK ((type = 'ACCIDENT') = (assurance IS NOT NULL)),
    CONSTRAINT incident_declaration CHECK ((assurance IS NOT DISTINCT FROM 'DECLAREE') = (declaree_le IS NOT NULL)),
    CONSTRAINT incident_clos CHECK ((clos_le IS NULL) = (suite IS NULL))
);
CREATE INDEX incident_vehicule_idx ON vehicules.incident_vehicule (vehicule_id, date_incident DESC);
COMMENT ON COLUMN vehicules.incident_vehicule.conducteur_id IS 'Agent (rh.agent), sans clé étrangère : V4 passe avant V6.';
COMMENT ON COLUMN vehicules.incident_vehicule.cout IS 'Frais hors réparation liée, dont le coût reste sur l''entretien.';

-- Photos et constat : le fichier est sur le volume des pièces, comme pour les RH.
CREATE TABLE vehicules.photo_incident (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    incident_id bigint NOT NULL REFERENCES vehicules.incident_vehicule (id),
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
CREATE INDEX photo_incident_idx ON vehicules.photo_incident (incident_id);
