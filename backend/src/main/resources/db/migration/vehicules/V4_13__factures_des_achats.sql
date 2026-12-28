-- Factures des achats du parc (Orelus, 28 déc. 2026) : véhicule, bons de carburant, bon de génératrice, entretien, pièce,
-- papier, frais d'accident. Celle d'une réparation reste sur sa demande (fichier_reparation).
CREATE TABLE vehicules.facture (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nature      varchar(15) NOT NULL CHECK (nature IN ('VEHICULE', 'BONS', 'GENERATRICE', 'ENTRETIEN', 'PIECE', 'PAPIER', 'ACCIDENT')),
    objet_id    bigint NOT NULL,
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
CREATE INDEX facture_objet_idx ON vehicules.facture (nature, objet_id);
COMMENT ON COLUMN vehicules.facture.objet_id IS 'Achat, dans la table que dit la nature. Le service refuse de supprimer un achat qui a une facture.';
