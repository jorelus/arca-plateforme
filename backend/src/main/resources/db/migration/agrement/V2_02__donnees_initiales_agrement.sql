-- Données de départ du module Certificats : types de compagnie, modèles provisoires,
-- permissions et rôles. Les modèles sont à remplacer par les textes validés par l'ARCA
-- (« modèles définis plus tard », D-04) : ils se modifient dans l'interface.

INSERT INTO agrement.type_compagnie (code, libelle) VALUES
    ('ASSUREUR',      'Compagnie d''assurance'),
    ('REASSUREUR',    'Compagnie de réassurance'),
    ('COURTIER',      'Courtier d''assurance'),
    ('AGENT_GENERAL', 'Agent général d''assurance');

INSERT INTO agrement.modele_certificat (type_compagnie_id, titre, texte, mention_bas)
SELECT t.id, 'CERTIFICAT D''AGRÉMENT',
       'L''Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que '
       || '{raison_sociale} est agréé(e) en qualité de ' || lower(t.libelle)
       || ', conformément à la décision n° {reference_decision} du {date_decision}.'
       || E'\n\n'
       || 'Le présent certificat demeure valable jusqu''au retrait de l''agrément.',
       'Modèle provisoire, à remplacer par le texte validé par l''ARCA.'
FROM agrement.type_compagnie t;

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('AGREMENT_NOM_RECHERCHER',       'AGREMENT', 'Rechercher la disponibilité d''un nom et voir les noms similaires', false),
    ('AGREMENT_REGISTRE_CONSULTER',   'AGREMENT', 'Consulter le registre des agréments et les fiches des compagnies (consultation tracée)', true),
    ('AGREMENT_REGISTRE_EXPORTER',    'AGREMENT', 'Exporter le registre des certificats', true),
    ('AGREMENT_COMPAGNIE_GERER',      'AGREMENT', 'Enregistrer une compagnie approuvée, ses décisions (suspension, retrait) et la reprise SYSADEC', true),
    ('AGREMENT_CERTIFICAT_GENERER',   'AGREMENT', 'Générer un certificat d''agrément numéroté', true),
    ('AGREMENT_CERTIFICAT_REIMPRIMER','AGREMENT', 'Réimprimer un certificat (duplicata)', true),
    ('AGREMENT_CERTIFICAT_ANNULER',   'AGREMENT', 'Annuler un certificat', true),
    ('AGREMENT_PARAMETRER',           'AGREMENT', 'Paramétrer les types de compagnie, les modèles de certificat et le signataire', true);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('AGENT_CERTIFICATS', 'Agent habilité Certificats',
     'Enregistre les compagnies approuvées, génère, réimprime ou annule un certificat (section 3).', 'AGREMENT', true, false),
    ('AGENT_GUICHET_AGREMENT', 'Agent au guichet (agréments)',
     'Recherche la disponibilité d''un nom et consulte les fiches similaires (section 3).', 'AGREMENT', true, false),
    ('RESPONSABLE_AGREMENT', 'Responsable des agréments',
     'Tout le module Certificats, y compris les modèles et le signataire.', 'AGREMENT', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON p.module = 'AGREMENT' AND p.code <> 'AGREMENT_PARAMETRER'
WHERE r.code = 'AGENT_CERTIFICATS';

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON p.code IN ('AGREMENT_NOM_RECHERCHER', 'AGREMENT_REGISTRE_CONSULTER')
WHERE r.code = 'AGENT_GUICHET_AGREMENT';

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.module = 'AGREMENT'
WHERE r.code = 'RESPONSABLE_AGREMENT';

-- Lecture seule pour la Direction générale, l'auditeur interne et l'administrateur (D-12) ;
-- l'auditeur peut aussi exporter le registre.
INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON p.code IN ('AGREMENT_NOM_RECHERCHER', 'AGREMENT_REGISTRE_CONSULTER')
WHERE r.code IN ('DIRECTION_GENERALE', 'AUDITEUR_INTERNE', 'ADMIN_PLATEFORME');

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code = 'AGREMENT_REGISTRE_EXPORTER'
WHERE r.code = 'AUDITEUR_INTERNE';
