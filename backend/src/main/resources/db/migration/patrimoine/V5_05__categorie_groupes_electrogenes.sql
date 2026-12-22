-- Les génératrices sont des biens de la logistique ; le module Véhicules y rattache leurs bons de
-- carburant (gallons et montant ; Orelus, 22 déc. 2026).
INSERT INTO patrimoine.categorie (code, libelle, domaine, champs_informatiques)
VALUES ('GEN', 'Groupe électrogène (génératrice)', 'LOGISTIQUE', false)
ON CONFLICT (code) DO NOTHING;
