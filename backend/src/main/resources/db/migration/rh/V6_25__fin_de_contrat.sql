-- Alertes de la RH avant une échéance (Orelus, 28 déc. 2026) : la fin du contrat en cours manquait au dossier.
-- Les autres échéances (stage, détachement, disponibilité, retraite) se calculent d'après ce qui y est déjà.
ALTER TABLE rh.agent ADD COLUMN date_fin_contrat date;
COMMENT ON COLUMN rh.agent.date_fin_contrat IS
    'Dernier jour du contrat en cours (contractuel ou consultant) ; à remettre à jour à chaque renouvellement.';
COMMENT ON COLUMN rh.avis_envoye.jour IS
    'Jour de l''avis ; pour une échéance (nature FIN_…, RETRAITE…), la date de l''échéance : une date changée est avisée de nouveau.';
