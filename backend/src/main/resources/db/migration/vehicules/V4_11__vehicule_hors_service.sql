-- Mise hors service avec un motif et une date (Orelus, 23 déc. 2026) ; le directeur administratif peut aussi la décider.
ALTER TABLE vehicules.vehicule
    ADD COLUMN hors_service_le date,
    ADD COLUMN hors_service_motif varchar(500),
    ADD COLUMN hors_service_dab boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN vehicules.vehicule.hors_service_dab IS 'Décidée par le directeur dont relève le parc : lui seul remet le véhicule en service, même après une réparation.';
