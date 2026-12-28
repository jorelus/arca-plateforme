-- Factures des achats et des réparations du Patrimoine (Orelus, 28 déc. 2026) : scan ou photo joint au bien,
-- à la licence ou à la maintenance ; le fichier est sur le volume des pièces. Une facture retirée quitte
-- les écrans, mais la ligne et le fichier restent.
CREATE TABLE patrimoine.facture (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bien_id        bigint REFERENCES patrimoine.bien (id),
    licence_id     bigint REFERENCES patrimoine.licence (id),
    maintenance_id bigint REFERENCES patrimoine.maintenance (id),
    nom            varchar(255) NOT NULL,
    type_mime      varchar(100) NOT NULL,
    taille         bigint NOT NULL,
    empreinte      varchar(64) NOT NULL,
    chemin         varchar(500) NOT NULL,
    retiree_le     timestamptz,
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    CONSTRAINT facture_un_seul_objet CHECK (num_nonnulls(bien_id, licence_id, maintenance_id) = 1)
);
CREATE INDEX facture_bien_idx ON patrimoine.facture (bien_id) WHERE retiree_le IS NULL;
CREATE INDEX facture_licence_idx ON patrimoine.facture (licence_id) WHERE retiree_le IS NULL;
CREATE INDEX facture_maintenance_idx ON patrimoine.facture (maintenance_id) WHERE retiree_le IS NULL;
