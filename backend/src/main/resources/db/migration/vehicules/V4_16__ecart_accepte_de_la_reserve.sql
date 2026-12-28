-- Écart accepté au contrôle de la réserve de carburant (Orelus, 28 déc. 2026) : une part des gallons sortis en 30 jours,
-- plus quelques gallons pour la précision de la mesure. Même calcul que la règle américaine 40 CFR 280.43(a), qui accepte
-- 1 % plus 130 gallons par mois pour les grandes cuves des stations ; la partie fixe est ici réduite à 5 gallons.
ALTER TABLE vehicules.parametres
    ADD COLUMN reserve_ecart_pourcent numeric(4, 1) NOT NULL DEFAULT 1 CHECK (reserve_ecart_pourcent BETWEEN 0 AND 20),
    ADD COLUMN reserve_ecart_gallons numeric(6, 1) NOT NULL DEFAULT 5 CHECK (reserve_ecart_gallons BETWEEN 0 AND 1000);

ALTER TABLE vehicules.mouvement_reserve
    ADD COLUMN ecart_cumule numeric(10, 2),
    ADD COLUMN ecart_accepte numeric(10, 2) CHECK (ecart_accepte >= 0),
    ADD COLUMN anormal boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN vehicules.mouvement_reserve.ecart_cumule IS 'Somme des écarts sur 30 jours, ce contrôle compris ; vide avant V4_16.';
COMMENT ON COLUMN vehicules.mouvement_reserve.ecart_accepte IS 'Écart accepté le jour du contrôle ; un réglage changé ensuite ne le modifie pas.';
