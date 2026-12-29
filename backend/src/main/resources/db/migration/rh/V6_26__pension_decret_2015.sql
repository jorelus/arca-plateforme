-- Règles du décret du 9 octobre 2015 sur la pension civile (Orelus, 29 déc. 2026 : « suivre à la lettre »).
-- SIGA ne calcule pas le montant de la pension : ce n'est pas du ressort de l'ARCA (Orelus, 29 déc.).

-- Mois cotisés (art. 4 : 60 mois) : SIGA compte le service à l'ARCA, la RH complète d'après les relevés.
ALTER TABLE rh.protection_sociale
    ADD COLUMN mois_cotises_ailleurs integer CHECK (mois_cotises_ailleurs BETWEEN 0 AND 720),
    ADD COLUMN mois_sans_cotisation integer CHECK (mois_sans_cotisation BETWEEN 0 AND 720),
    ADD COLUMN retraite_anticipee_demandee_le date;
COMMENT ON COLUMN rh.protection_sociale.mois_cotises_ailleurs IS
    'Mois cotisés au fonds de pension dans une autre institution publique, avant l''ARCA.';
COMMENT ON COLUMN rh.protection_sociale.mois_sans_cotisation IS
    'Mois à l''ARCA sans cotisation versée, hors disponibilités (déjà déduites d''après la carrière).';
COMMENT ON COLUMN rh.protection_sociale.retraite_anticipee_demandee_le IS
    'Demande de l''agent : la rente anticipée est son choix (art. 2, 12).';
COMMENT ON COLUMN rh.protection_sociale.date_retraite_prevue IS
    'Date retenue par la RH ; vide : 58 ans et 60 mois cotisés (décret du 9 octobre 2015, art. 4).';

-- Enfant majeur frappé d'une incapacité absolue de travailler : il garde droit à la réversion (art. 12).
ALTER TABLE rh.proche ADD COLUMN incapacite boolean NOT NULL DEFAULT false;

-- Incapacité permanente : pension sans condition d'âge (art. 20 à 22).
ALTER TABLE rh.agent DROP CONSTRAINT agent_motif_depart_check;
ALTER TABLE rh.agent ADD CONSTRAINT agent_motif_depart_check
    CHECK (motif_depart IN ('DEMISSION', 'RETRAITE', 'INCAPACITE', 'FIN_CONTRAT', 'REVOCATION', 'DECES',
                            'MUTATION_EXTERNE', 'AUTRE'));

-- Pièces de la demande de pension (art. 8) qui n'avaient pas leur nature.
ALTER TABLE rh.piece_jointe DROP CONSTRAINT piece_jointe_categorie_check;
ALTER TABLE rh.piece_jointe ADD CONSTRAINT piece_jointe_categorie_check
    CHECK (categorie IN ('IDENTITE', 'CARTE_FISCALE', 'ACTE_NAISSANCE', 'ACTE_MARIAGE', 'DIPLOME', 'CV', 'CONTRAT',
                         'NOMINATION', 'AFFECTATION', 'EVALUATION', 'FORMATION', 'ATTESTATION', 'CORRESPONDANCE',
                         'DISCIPLINE', 'MEDICAL', 'CONGE', 'AUTRE'));
