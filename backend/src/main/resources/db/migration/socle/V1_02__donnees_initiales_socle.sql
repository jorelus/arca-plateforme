-- Données de départ du socle : racine de l'organigramme, permissions et rôles système.

INSERT INTO direction (code, libelle, sigle, type, parent_id)
VALUES ('DG', 'Direction générale', 'DG', 'DIRECTION_GENERALE', NULL);

INSERT INTO permission (code, module, libelle, sensible) VALUES
    ('SOCLE_ORGANIGRAMME_LIRE',  'SOCLE', 'Consulter l''organigramme', false),
    ('SOCLE_ORGANIGRAMME_GERER', 'SOCLE', 'Créer, modifier ou retirer une direction ou un service', true),
    ('SOCLE_UTILISATEUR_LIRE',   'SOCLE', 'Consulter les comptes', false),
    ('SOCLE_UTILISATEUR_GERER',  'SOCLE', 'Créer, modifier, suspendre ou désactiver un compte', true),
    ('SOCLE_ROLE_LIRE',          'SOCLE', 'Consulter les rôles et leurs permissions', false),
    ('SOCLE_ROLE_GERER',         'SOCLE', 'Créer ou modifier un rôle', true),
    ('SOCLE_ROLE_ATTRIBUER',     'SOCLE', 'Attribuer ou retirer un rôle', true),
    ('SOCLE_AUDIT_LIRE',         'SOCLE', 'Consulter le journal d''audit', true),
    ('SOCLE_AUDIT_EXPORTER',     'SOCLE', 'Exporter le journal d''audit', true);

INSERT INTO role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('ADMIN_PLATEFORME', 'Administrateur de la plateforme',
     'Crée les comptes, attribue les rôles, gère l''organigramme (D-12, D-14).', 'SOCLE', true, true),
    ('AUDITEUR_INTERNE', 'Auditeur interne',
     'Consulte les données et le journal d''audit en lecture seule (D-12).', 'SOCLE', true, false),
    ('DIRECTION_GENERALE', 'Direction générale',
     'Consulte les tableaux de bord et les registres, en lecture seule (D-12).', 'SOCLE', true, false);

INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r JOIN permission p ON p.module = 'SOCLE'
WHERE r.code = 'ADMIN_PLATEFORME';

INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r JOIN permission p
  ON p.code IN ('SOCLE_ORGANIGRAMME_LIRE', 'SOCLE_UTILISATEUR_LIRE', 'SOCLE_ROLE_LIRE',
                'SOCLE_AUDIT_LIRE', 'SOCLE_AUDIT_EXPORTER')
WHERE r.code = 'AUDITEUR_INTERNE';

INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r JOIN permission p
  ON p.code IN ('SOCLE_ORGANIGRAMME_LIRE')
WHERE r.code = 'DIRECTION_GENERALE';
