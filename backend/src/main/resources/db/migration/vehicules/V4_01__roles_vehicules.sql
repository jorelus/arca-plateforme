-- Permissions et rôles du module Véhicules.
-- La logistique gère le parc ; le directeur administratif, dont elle relève, voit tout et valide en
-- dernier (Orelus, 22 déc. 2026 ; D-52). La DG et l'auditeur interne consultent. L'administrateur
-- de la plateforme n'a aucun droit métier.

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('VEHICULES_GERER',            'VEHICULES', 'Gérer le parc : véhicules, affectations, missions, entretiens, carburant', false),
    ('VEHICULES_CONSULTER',        'VEHICULES', 'Consulter le parc, les missions et le carburant', false),
    ('VEHICULES_DEMANDE_CREER',    'VEHICULES', 'Demander un véhicule pour une mission de son service ou de sa direction', false),
    ('VEHICULES_DEMANDE_OFFICE',   'VEHICULES', 'Ses demandes de véhicule sont validées d''office pour sa direction (directeur et adjoint)', false),
    ('VEHICULES_DEMANDE_VALIDER',  'VEHICULES', 'Valider ou refuser les demandes de véhicule de sa direction', false);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('GESTIONNAIRE_PARC', 'Gestionnaire du parc de véhicules',
     'Logistique : tient le parc, attribue les véhicules aux missions, suit les entretiens, les documents et le carburant.',
     'VEHICULES', true, false),
    ('DIRECTEUR_ADJOINT', 'Directeur adjoint',
     'Adjoint d''un directeur, sur sa direction (D-53) : demande un véhicule pour une mission, sans validation de sa direction.',
     'SOCLE', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM (VALUES ('GESTIONNAIRE_PARC',  'VEHICULES_GERER'),
             ('DIRECTION_GENERALE', 'VEHICULES_CONSULTER'),
             ('AUDITEUR_INTERNE',   'VEHICULES_CONSULTER'),
             ('CHEF_SERVICE',       'VEHICULES_DEMANDE_CREER'),
             ('DIRECTEUR',          'VEHICULES_DEMANDE_CREER'),
             ('DIRECTEUR',          'VEHICULES_DEMANDE_OFFICE'),
             ('DIRECTEUR',          'VEHICULES_DEMANDE_VALIDER'),
             ('DIRECTEUR_ADJOINT',  'VEHICULES_DEMANDE_CREER'),
             ('DIRECTEUR_ADJOINT',  'VEHICULES_DEMANDE_OFFICE')) AS v (role, permission)
JOIN socle.role r ON r.code = v.role
JOIN socle.permission p ON p.code = v.permission;
