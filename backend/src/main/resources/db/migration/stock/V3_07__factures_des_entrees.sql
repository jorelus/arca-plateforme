-- Factures des achats du Stock (Orelus, 28 déc. 2026) : scan ou photo joint à la livraison ; le fichier
-- est sur le volume des pièces. Une facture retirée quitte les écrans, mais la ligne et le fichier restent.
CREATE TABLE stock.facture_entree (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entree_id   bigint NOT NULL REFERENCES stock.entree (id),
    nom         varchar(255) NOT NULL,
    type_mime   varchar(100) NOT NULL,
    taille      bigint NOT NULL,
    empreinte   varchar(64) NOT NULL,
    chemin      varchar(500) NOT NULL,
    retiree_le  timestamptz,
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0
);
CREATE INDEX facture_entree_idx ON stock.facture_entree (entree_id) WHERE retiree_le IS NULL;
