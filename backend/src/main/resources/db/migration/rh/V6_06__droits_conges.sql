-- Droits à congé selon le statut et l'ancienneté (décret du 17 mai 2005 portant révision du statut
-- général de la fonction publique, art. 107 à 126), demandés par Orelus le 10 déc. 2026.

-- Le stagiaire (art. 58 : lauréat d'un concours en période probatoire de 3 à 6 mois) est un statut d'emploi.
ALTER TABLE rh.agent DROP CONSTRAINT agent_statut_emploi_check;
ALTER TABLE rh.agent ADD CONSTRAINT agent_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'AUTRE'));
ALTER TABLE rh.periode_service DROP CONSTRAINT periode_service_statut_emploi_check;
ALTER TABLE rh.periode_service ADD CONSTRAINT periode_service_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'AUTRE'));

-- Un type peut se déduire du solde d'un autre (autorisations d'absence imputées sur le congé annuel,
-- art. 109) et être plafonné, par demande ou par exercice (paternité 5 jours, maladie 1 mois sur 12).
ALTER TABLE rh.type_conge
    ADD COLUMN impute_sur_id bigint REFERENCES rh.type_conge (id),
    ADD COLUMN plafond_jours integer CHECK (plafond_jours IS NULL OR plafond_jours > 0),
    ADD COLUMN plafond_par_exercice boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT type_conge_imputation_check CHECK (impute_sur_id IS NULL OR NOT decompte_solde),
    ADD CONSTRAINT type_conge_imputation_soi_check CHECK (impute_sur_id IS NULL OR impute_sur_id <> id);
COMMENT ON COLUMN rh.type_conge.impute_sur_id IS 'Type dont le solde est débité par ce congé (art. 109).';
COMMENT ON COLUMN rh.type_conge.plafond_jours IS 'Jours ouvrables au plus, par demande ou par exercice selon plafond_par_exercice.';

-- Échelle des droits d'un type à solde, par statut d'emploi et années de service accomplies au début de
-- l'exercice. La ligne retenue est celle dont annees_min est la plus grande sans dépasser l'ancienneté.
CREATE TABLE rh.droit_conge (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type_conge_id  bigint NOT NULL REFERENCES rh.type_conge (id),
    statut_emploi  varchar(20) NOT NULL
        CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'AUTRE')),
    annees_min     integer NOT NULL CHECK (annees_min >= 0),
    jours          integer NOT NULL CHECK (jours >= 0),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    UNIQUE (type_conge_id, statut_emploi, annees_min)
);

-- Art. 110 : 15 jours ouvrables les 5 premières années, 20 de la 6e à la 10e, 25 à partir de la 11e.
-- Même échelle pour les contractuels : l'ARCA, administration publique, applique les mêmes règles à
-- tous (Orelus, 10 déc.). Stagiaires : aucun congé annuel (Orelus). Autres : 15 jours.
INSERT INTO rh.droit_conge (type_conge_id, statut_emploi, annees_min, jours)
SELECT t.id, v.statut, v.annees, v.jours
FROM rh.type_conge t,
     (VALUES ('FONCTIONNAIRE', 0, 15), ('FONCTIONNAIRE', 5, 20), ('FONCTIONNAIRE', 10, 25),
             ('CONTRACTUEL', 0, 15), ('CONTRACTUEL', 5, 20), ('CONTRACTUEL', 10, 25),
             ('STAGIAIRE', 0, 0), ('AUTRE', 0, 15)) AS v (statut, annees, jours)
WHERE t.code = 'ANNUEL';

-- Types du statut (art. 107 à 126). Aucun ne se déduit du congé annuel (art. 123), sauf les
-- autorisations d'absence (art. 109).
-- Maladie : « un mois au plus sur douze mois de service » (art. 120), compté 22 jours ouvrables par exercice.
UPDATE rh.type_conge SET plafond_jours = 22, plafond_par_exercice = true WHERE code = 'MALADIE';
-- Maternité : 12 semaines (art. 121), soit 60 jours ouvrables.
UPDATE rh.type_conge SET plafond_jours = 60 WHERE code = 'MATERNITE';
UPDATE rh.type_conge SET plafond_jours = 5 WHERE code = 'PATERNITE';
UPDATE rh.type_conge SET libelle = 'Autorisation d''absence',
       impute_sur_id = (SELECT id FROM rh.type_conge WHERE code = 'ANNUEL')
WHERE code = 'EXCEPTIONNEL';
INSERT INTO rh.type_conge (code, libelle, decompte_solde, justificatif_requis, plafond_jours) VALUES
    ('PRESENCE_PARENTALE', 'Congé de présence parentale', false, false, 5),
    ('FORMATION', 'Congé de formation', false, true, NULL);
