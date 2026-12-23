-- Papiers scannés ou photographiés (Orelus, 23 déc. 2026) : le fichier est sur le volume des pièces.
CREATE TABLE vehicules.scan_document (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id bigint NOT NULL REFERENCES vehicules.document_vehicule (id),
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
CREATE INDEX scan_document_idx ON vehicules.scan_document (document_id);

-- Photo du véhicule, une seule, montrée sur sa fiche.
CREATE TABLE vehicules.photo_vehicule (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id bigint NOT NULL UNIQUE REFERENCES vehicules.vehicule (id),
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
