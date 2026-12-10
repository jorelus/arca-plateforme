-- Données de départ des congés : types, jours fériés, permissions, rôles et circuit par défaut.
-- Circuit repris du formulaire de congé annuel du MEF (en attendant celui de l'ARCA, établi par la DG) :
-- avis du supérieur immédiat, du directeur, du directeur général adjoint ; contrôle et approbation de la
-- DRH ; décision finale de la Direction générale (D-41). Tout se modifie en base sans développement.

-- Droit annuel par défaut : 15 jours ouvrables, À CONFIRMER par la DRH (statut de la Fonction publique,
-- décret de 2005, art. 107 à 110). Modifiable dans les paramètres et agent par agent.
INSERT INTO rh.type_conge (code, libelle, decompte_solde, jours_par_exercice, justificatif_requis) VALUES
    ('ANNUEL',      'Congé annuel',              true,  15,   false),
    ('MALADIE',     'Congé de maladie',          false, NULL, true),
    ('MATERNITE',   'Congé de maternité',        false, NULL, true),
    ('PATERNITE',   'Congé de paternité',        false, NULL, false),
    ('EXCEPTIONNEL','Permission exceptionnelle', false, NULL, false),
    ('SANS_SOLDE',  'Congé sans solde',          false, NULL, false);

-- Jours fériés légaux d'Haïti pour 2026 et 2027 (fêtes mobiles calculées d'après Pâques). À compléter
-- chaque année par la DRH.
INSERT INTO rh.jour_ferie (date, libelle) VALUES
    ('2026-01-01', 'Fête de l''Indépendance'), ('2026-01-02', 'Jour des Aïeux'),
    ('2026-02-16', 'Lundi gras'), ('2026-02-17', 'Mardi gras'), ('2026-04-03', 'Vendredi saint'),
    ('2026-05-01', 'Fête de l''Agriculture et du Travail'), ('2026-05-14', 'Ascension'),
    ('2026-05-18', 'Fête du Drapeau et de l''Université'), ('2026-06-04', 'Fête-Dieu'),
    ('2026-10-17', 'Anniversaire de la mort de Dessalines'), ('2026-11-01', 'Toussaint'),
    ('2026-11-02', 'Fête des Morts'), ('2026-11-18', 'Bataille de Vertières'), ('2026-12-25', 'Noël'),
    ('2027-01-01', 'Fête de l''Indépendance'), ('2027-01-02', 'Jour des Aïeux'),
    ('2027-02-08', 'Lundi gras'), ('2027-02-09', 'Mardi gras'), ('2027-03-26', 'Vendredi saint'),
    ('2027-05-01', 'Fête de l''Agriculture et du Travail'), ('2027-05-06', 'Ascension'),
    ('2027-05-18', 'Fête du Drapeau et de l''Université'), ('2027-05-27', 'Fête-Dieu'),
    ('2027-10-17', 'Anniversaire de la mort de Dessalines'), ('2027-11-01', 'Toussaint'),
    ('2027-11-02', 'Fête des Morts'), ('2027-11-18', 'Bataille de Vertières'), ('2027-12-25', 'Noël');

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_CONGE_SAISIR_POUR_AUTRUI', 'RH', 'Saisir la demande de congé d''un agent de son service qui n''a pas de compte', false),
    ('RH_CONGE_AVIS_SERVICE',       'RH', 'Donner l''avis du supérieur immédiat sur les congés de son service', false),
    ('RH_CONGE_AVIS_DIRECTION',     'RH', 'Donner l''avis du directeur sur les congés de sa direction', false),
    ('RH_CONGE_AVIS_DGA',           'RH', 'Donner l''avis du directeur général adjoint sur les congés', false),
    ('RH_CONGE_CONTROLER',          'RH', 'Contrôler le solde et approuver les congés pour la DRH, accorder une dérogation (RG-18)', true),
    ('RH_CONGE_DECIDER',            'RH', 'Décider en dernier d''un congé : accordé ou refusé (D-41)', true),
    ('RH_CONGE_PARAMETRER',         'RH', 'Paramétrer types de congé, jours fériés, circuit et droits des agents', true);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('DGA', 'Directeur général adjoint',
     'Donne son avis sur les congés, après le directeur (formulaire de congé). Portée : toute l''ARCA.', 'SOCLE', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON (r.code = 'CHEF_SERVICE' AND p.code IN ('RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_AVIS_SERVICE'))
  OR (r.code = 'DIRECTEUR' AND p.code IN ('RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_AVIS_DIRECTION'))
  OR (r.code = 'DGA' AND p.code = 'RH_CONGE_AVIS_DGA')
  OR (r.code = 'GESTIONNAIRE_RH' AND p.code IN ('RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_CONTROLER', 'RH_CONGE_PARAMETRER'))
  OR (r.code = 'DIRECTION_GENERALE' AND p.code = 'RH_CONGE_DECIDER');

INSERT INTO rh.etape_circuit_conge (ordre, code, libelle, nature, permission, portee) VALUES
    (10, 'AVIS_SUPERIEUR', 'Avis du supérieur hiérarchique immédiat', 'AVIS',     'RH_CONGE_AVIS_SERVICE',   'SERVICE'),
    (20, 'AVIS_DIRECTEUR', 'Avis du directeur',                        'AVIS',     'RH_CONGE_AVIS_DIRECTION', 'DIRECTION'),
    (30, 'AVIS_DGA',       'Avis du directeur général adjoint',        'AVIS',     'RH_CONGE_AVIS_DGA',       'ARCA'),
    (40, 'CONTROLE_DRH',   'Contrôle et approbation de la DRH',        'CONTROLE', 'RH_CONGE_CONTROLER',      'ARCA'),
    (50, 'DECISION_DG',    'Décision de la Direction générale',        'DECISION', 'RH_CONGE_DECIDER',        'ARCA');
