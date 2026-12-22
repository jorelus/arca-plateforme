-- Droits : la DRH organise (même partage que pour les dossiers : seul le DRH supprime, ses chefs de
-- service modifient, le gestionnaire RH lit). Le supérieur et l'agent n'ont besoin d'aucune permission :
-- chacun n'atteint que les évaluations où il est désigné. La DG, l'auditeur et l'administrateur ne
-- voient pas les évaluations des autres (comme les dossiers, RG-20).
INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('EVALUATION_CONSULTER', 'EVALUATION', 'Suivre les campagnes et consulter les évaluations du personnel (consultation tracée)', true),
    ('EVALUATION_GERER',     'EVALUATION', 'Créer les questionnaires et les campagnes, désigner les évaluateurs', true),
    ('EVALUATION_SUPPRIMER', 'EVALUATION', 'Supprimer un questionnaire ou une campagne en brouillon', true);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
    ON (r.code = 'DIRECTEUR_RH' AND p.code IN ('EVALUATION_CONSULTER', 'EVALUATION_GERER', 'EVALUATION_SUPPRIMER'))
    OR (r.code = 'CHEF_SERVICE_RH' AND p.code IN ('EVALUATION_CONSULTER', 'EVALUATION_GERER'))
    OR (r.code = 'GESTIONNAIRE_RH' AND p.code = 'EVALUATION_CONSULTER');

-- Questionnaire de départ : PROPOSITION à faire valider par l'ARCA, modifiable dans l'interface. Les quatre
-- premières rubriques sont les critères de l'article 72 du décret ; la cinquième prépare l'entretien (art. 73).
INSERT INTO evaluation.questionnaire (intitule, description) VALUES
    ('Évaluation annuelle (modèle de départ)',
     'Proposition de départ, à adapter par la DRH. Rubriques tirées de l''article 72 du décret du 17 mai 2005.');

INSERT INTO evaluation.question (questionnaire_id, ordre, rubrique, libelle, type, repondant, obligatoire)
SELECT q.id, v.ordre, v.rubrique, v.libelle, v.type, v.repondant, v.obligatoire
FROM evaluation.questionnaire q CROSS JOIN (VALUES
    (1,  'CONNAISSANCES', 'Maîtrise les connaissances et les techniques nécessaires à son poste.', 'NOTE', 'LES_DEUX', true),
    (2,  'CONNAISSANCES', 'Connaît les textes, les règles et les procédures qui s''appliquent à son travail.', 'NOTE', 'LES_DEUX', true),
    (3,  'EFFICACITE',    'Atteint les objectifs fixés pour la période.', 'NOTE', 'LES_DEUX', true),
    (4,  'EFFICACITE',    'Rend un travail exact et soigné.', 'NOTE', 'LES_DEUX', true),
    (5,  'EFFICACITE',    'Respecte les délais.', 'NOTE', 'LES_DEUX', true),
    (6,  'ORGANISATION',  'Planifie son travail et respecte les priorités.', 'NOTE', 'LES_DEUX', true),
    (7,  'ORGANISATION',  'Travaille avec méthode et tient ses dossiers à jour.', 'NOTE', 'LES_DEUX', true),
    (8,  'QUALITES',      'Est assidu et ponctuel.', 'NOTE', 'LES_DEUX', true),
    (9,  'QUALITES',      'Coopère avec ses collègues et accueille bien le public.', 'NOTE', 'LES_DEUX', true),
    (10, 'QUALITES',      'Fait preuve d''initiative et du sens des responsabilités.', 'NOTE', 'LES_DEUX', true),
    (11, 'QUALITES',      'Respecte la discrétion professionnelle.', 'NOTE', 'LES_DEUX', true),
    (12, 'ENTRETIEN',     'Quelles ont été vos principales réalisations pendant la période ?', 'TEXTE', 'AGENT', true),
    (13, 'ENTRETIEN',     'Quelles difficultés avez-vous rencontrées dans votre travail ?', 'TEXTE', 'AGENT', false),
    (14, 'ENTRETIEN',     'De quels moyens ou de quel appui avez-vous besoin ?', 'TEXTE', 'AGENT', false),
    (15, 'ENTRETIEN',     'Quelles formations souhaitez-vous suivre ?', 'TEXTE', 'AGENT', false),
    (16, 'ENTRETIEN',     'Quels sont les points forts de l''agent ?', 'TEXTE', 'SUPERIEUR', true),
    (17, 'ENTRETIEN',     'Quels points l''agent doit-il améliorer ?', 'TEXTE', 'SUPERIEUR', true)
) AS v(ordre, rubrique, libelle, type, repondant, obligatoire);
