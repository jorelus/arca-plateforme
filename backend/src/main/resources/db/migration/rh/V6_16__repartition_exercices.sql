-- Congé à cheval sur deux exercices (Orelus, 21 déc. 2026) : les jours qui tombent après le début du
-- nouvel exercice, et ceux de l'exercice qui finit que son solde ne couvre plus, sont déduits de
-- l'exercice suivant. Les demandes déjà déposées restent imputées sur l'exercice de leur début.
ALTER TABLE rh.demande_conge
    ADD COLUMN jours_exercice_suivant integer NOT NULL DEFAULT 0
        CHECK (jours_exercice_suivant >= 0 AND jours_exercice_suivant <= jours_ouvrables);

-- Reprise des soldes (Orelus, 21 déc. 2026) : jours de congé déjà pris avant SIGA (hors SIGA) dans un
-- exercice, saisis une fois par la DRH ; ils se déduisent comme des congés accordés.
ALTER TABLE rh.solde_conge
    ADD COLUMN jours_pris_hors_siga integer NOT NULL DEFAULT 0 CHECK (jours_pris_hors_siga >= 0);
