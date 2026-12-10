-- Permissions et rôle du module RH (section 3 : « Gestionnaire RH »).
-- RG-20 : seuls l'agent lui-même et les gestionnaires RH voient un dossier du personnel. La
-- Direction générale, l'auditeur interne et l'administrateur n'ont donc aucun droit sur les dossiers.
-- La consultation de son propre dossier ne demande aucune permission.

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_DOSSIER_LIRE',  'RH', 'Consulter les dossiers du personnel (chaque consultation est tracée)', true),
    ('RH_DOSSIER_GERER', 'RH', 'Créer et mettre à jour les dossiers du personnel, leurs pièces et les départs', true);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('GESTIONNAIRE_RH', 'Gestionnaire RH',
     'Tient les dossiers du personnel, les congés et les présences (section 3). Portée habituelle : toute l''ARCA.',
     'RH', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p ON p.code IN ('RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER')
WHERE r.code = 'GESTIONNAIRE_RH';
