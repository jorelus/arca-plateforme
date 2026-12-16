-- Date de signature du contrat d'un agent contractuel (Orelus, 16 déc. 2026) : il a droit au congé
-- annuel dès le troisième mois qui suit. Sans elle, la date d'entrée en service sert de point de départ.
ALTER TABLE rh.agent ADD COLUMN date_contrat date;
COMMENT ON COLUMN rh.agent.date_contrat IS
    'Date de signature du contrat en cours (contractuel seulement) ; congé annuel ouvert 3 mois après.';
