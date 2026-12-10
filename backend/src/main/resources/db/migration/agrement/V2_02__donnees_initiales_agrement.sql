-- Données de départ du module Certificats : types de compagnie, modèles de certificat,
-- permissions et rôles. Les modèles restent modifiables dans l'interface (D-04).

INSERT INTO agrement.type_compagnie (code, libelle) VALUES
    ('ASSUREUR',      'Compagnie d''assurance'),
    ('REASSUREUR',    'Compagnie de réassurance'),
    ('COURTIER',      'Courtier d''assurance'),
    ('AGENT_GENERAL', 'Agent général d''assurance');

-- Modèles de certificat conçus pour l'ARCA (un par type). Un passage entre crochets
-- [ … ] n'est imprimé que si tous ses champs sont renseignés.
INSERT INTO agrement.modele_certificat (type_compagnie_id, titre, texte, mention_bas)
SELECT t.id, m.titre, m.texte, b.mention_bas
FROM agrement.type_compagnie t
JOIN (VALUES
  ('ASSUREUR', 'CERTIFICAT D''AGRÉMENT',
   'L''Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que la société '
   || '{raison_sociale}[ ({sigle})][, identifiant légal {identifiant_legal}][, siège social : {adresse}]'
   || '[, représentée par {representant}], est agréée en qualité de compagnie d''assurance et autorisée '
   || 'à pratiquer des opérations d''assurance sur le territoire de la République d''Haïti, '
   || 'en vertu de la décision n° {reference_decision} du {date_decision}.'
   || E'\n\n'
   || 'Le présent certificat est délivré pour servir et valoir ce que de droit. Il demeure valable '
   || 'tant que l''agrément n''a été ni suspendu ni retiré.'),
  ('REASSUREUR', 'CERTIFICAT D''AGRÉMENT',
   'L''Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que la société '
   || '{raison_sociale}[ ({sigle})][, identifiant légal {identifiant_legal}][, siège social : {adresse}]'
   || '[, représentée par {representant}], est agréée en qualité de compagnie de réassurance et autorisée '
   || 'à pratiquer des opérations de réassurance sur le territoire de la République d''Haïti, '
   || 'en vertu de la décision n° {reference_decision} du {date_decision}.'
   || E'\n\n'
   || 'Le présent certificat est délivré pour servir et valoir ce que de droit. Il demeure valable '
   || 'tant que l''agrément n''a été ni suspendu ni retiré.'),
  ('COURTIER', 'CERTIFICAT D''AGRÉMENT',
   'L''Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que '
   || '{raison_sociale}[ ({sigle})][, identifiant légal {identifiant_legal}][, adresse : {adresse}]'
   || '[, représenté(e) par {representant}], est agréé(e) en qualité de courtier d''assurance et autorisé(e) '
   || 'à exercer l''activité d''intermédiation en assurance sur le territoire de la République d''Haïti, '
   || 'en vertu de la décision n° {reference_decision} du {date_decision}.'
   || E'\n\n'
   || 'Le présent certificat est délivré pour servir et valoir ce que de droit. Il demeure valable '
   || 'tant que l''agrément n''a été ni suspendu ni retiré.'),
  ('AGENT_GENERAL', 'CERTIFICAT D''AGRÉMENT',
   'L''Autorité de Régulation et de Contrôle des Assurances (ARCA) certifie que '
   || '{raison_sociale}[ ({sigle})][, identifiant légal {identifiant_legal}][, adresse : {adresse}]'
   || '[, représenté(e) par {representant}], est agréé(e) en qualité d''agent général d''assurance et autorisé(e) '
   || 'à présenter des opérations d''assurance au nom de la ou des compagnies qui l''ont mandaté(e), '
   || 'sur le territoire de la République d''Haïti, en vertu de la décision n° {reference_decision} du {date_decision}.'
   || E'\n\n'
   || 'Le présent certificat est délivré pour servir et valoir ce que de droit. Il demeure valable '
   || 'tant que l''agrément n''a été ni suspendu ni retiré.')
) AS m(code, titre, texte) ON m.code = t.code
CROSS JOIN (VALUES ('Certificat n° {numero}. Toute rature ou surcharge rend ce document nul. '
   || 'Son authenticité peut être vérifiée auprès de l''ARCA.')) AS b(mention_bas);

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
