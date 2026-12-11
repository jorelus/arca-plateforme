-- Copie de nuit des noms vers le site web (CER-10, D-28) : chaque nuit, la plateforme envoie au site
-- public la liste des noms qui ne sont plus disponibles ; le site fait la recherche lui-même. La
-- plateforme n'est pas exposée à Internet : elle ne fait qu'émettre. Chaque envoi est tracé ici.

CREATE TABLE agrement.publication_site (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    debut             timestamptz NOT NULL DEFAULT now(),
    fin               timestamptz,
    statut            varchar(20) NOT NULL DEFAULT 'EN_COURS'
                      CHECK (statut IN ('EN_COURS', 'REUSSIE', 'ECHEC', 'NON_CONFIGUREE')),
    destination       varchar(300) NOT NULL,
    nombre            integer NOT NULL DEFAULT 0,
    empreinte_sha256  varchar(64) CHECK (empreinte_sha256 IS NULL OR length(empreinte_sha256) = 64),
    message           varchar(1000),
    lance_par         bigint
);
COMMENT ON TABLE agrement.publication_site IS 'Envois de la liste des noms au site web (CER-10).';
COMMENT ON COLUMN agrement.publication_site.statut IS
    'NON_CONFIGUREE : aucune adresse du site n''est réglée, la liste a seulement été préparée.';
COMMENT ON COLUMN agrement.publication_site.lance_par IS 'Vide pour l''envoi automatique de la nuit.';
CREATE INDEX publication_site_debut_idx ON agrement.publication_site (debut DESC);
