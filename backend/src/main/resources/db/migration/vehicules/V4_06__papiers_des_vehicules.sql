-- Papiers du véhicule (Orelus, 23 déc. 2026) : la vignette et l'autorisation de vitres teintées ont aussi
-- leur date d'expiration. IMMATRICULATION désigne la plaque.
ALTER TABLE vehicules.document_vehicule DROP CONSTRAINT document_vehicule_type_check;
ALTER TABLE vehicules.document_vehicule ADD CONSTRAINT document_vehicule_type_check
    CHECK (type IN ('ASSURANCE', 'VIGNETTE', 'IMMATRICULATION', 'VITRES_TEINTEES', 'INSPECTION', 'AUTRE'));
