-- Pièces usagées changées (Orelus, 23 déc. 2026) : toutes les pièces d'un véhicule, pas seulement la batterie et les pneus.
ALTER TABLE vehicules.remplacement_piece DROP CONSTRAINT remplacement_piece_type_check;
ALTER TABLE vehicules.remplacement_piece ADD CONSTRAINT remplacement_piece_type_check
    CHECK (type IN ('BATTERIE', 'PNEU', 'FILTRE', 'FREINS', 'COURROIE', 'BOUGIE', 'AMORTISSEUR', 'AUTRE'));
ALTER TABLE vehicules.remplacement_piece ADD COLUMN designation varchar(100);
ALTER TABLE vehicules.remplacement_piece ADD COLUMN quantite integer NOT NULL DEFAULT 1 CHECK (quantite BETWEEN 1 AND 100);
ALTER TABLE vehicules.remplacement_piece ADD CONSTRAINT remplacement_designation CHECK (type <> 'AUTRE' OR designation IS NOT NULL);
