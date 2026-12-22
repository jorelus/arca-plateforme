-- Mode de paiement du salaire et bénéficiaires de la pension (Orelus, 22 déc. 2026).
ALTER TABLE rh.agent ADD COLUMN mode_paiement varchar(20)
    CHECK (mode_paiement IN ('CHEQUE', 'VIREMENT'));
COMMENT ON COLUMN rh.agent.mode_paiement IS 'Paiement du salaire : chèque ou virement ; vide = non renseigné.';

-- Le bénéficiaire est un proche déjà au dossier : il n'est pas saisi deux fois.
ALTER TABLE rh.proche ADD COLUMN beneficiaire_pension boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN rh.proche.beneficiaire_pension IS
    'Reçoit la pension au décès de l''agent ; le partage est décidé par une autre direction (Orelus, 22 déc. 2026).';
