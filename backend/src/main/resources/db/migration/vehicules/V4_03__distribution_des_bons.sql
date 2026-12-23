-- Distribution des bons de carburant (Orelus, 23 déc. 2026). La dotation mensuelle (D-33) se compte en bons
-- par valeur. Elle va à une direction ou à un service, ou à une personne : DG, directeur, chef de service,
-- membre du Conseil d'administration. Le secrétariat d'une entité saisit les bons qu'il donne au chauffeur
-- pour un véhicule affecté à cette entité ; ils se déduisent de ce que l'entité a reçu.
ALTER TABLE vehicules.dotation_carburant RENAME COLUMN nombre_fiches TO nombre_bons;
ALTER TABLE vehicules.dotation_carburant
    ALTER COLUMN direction_id DROP NOT NULL,
    ADD COLUMN agent_id bigint,
    ADD COLUMN membre_conseil varchar(150),
    ADD CONSTRAINT dotation_un_seul_beneficiaire CHECK (num_nonnulls(direction_id, agent_id, membre_conseil) = 1);
COMMENT ON COLUMN vehicules.dotation_carburant.nombre_bons IS
    'Total des bons de dotation_coupure. Les dotations saisies avant V4_03 n''ont que ce nombre, sans valeurs.';
COMMENT ON COLUMN vehicules.dotation_carburant.agent_id IS 'Dossier RH (rh.agent), sans clé étrangère : dotation personnelle.';
COMMENT ON COLUMN vehicules.dotation_carburant.membre_conseil IS 'Nom : les membres du Conseil n''ont ni compte ni dossier (D-55).';
CREATE UNIQUE INDEX dotation_carburant_agent_uk ON vehicules.dotation_carburant (mois, agent_id) WHERE agent_id IS NOT NULL;
CREATE UNIQUE INDEX dotation_carburant_conseil_uk ON vehicules.dotation_carburant (mois, lower(membre_conseil))
    WHERE membre_conseil IS NOT NULL;

CREATE TABLE vehicules.dotation_coupure (
    dotation_id  bigint  NOT NULL REFERENCES vehicules.dotation_carburant (id) ON DELETE CASCADE,
    valeur       integer NOT NULL CHECK (valeur > 0),
    nombre       integer NOT NULL CHECK (nombre > 0),
    PRIMARY KEY (dotation_id, valeur)
);

ALTER TABLE vehicules.bon_carburant
    ADD COLUMN direction_id bigint REFERENCES socle.direction (id),
    ADD CONSTRAINT bon_direction_vehicule CHECK (direction_id IS NULL OR vehicule_id IS NOT NULL);
COMMENT ON COLUMN vehicules.bon_carburant.direction_id IS
    'Entité dont les bons ont servi ; vide quand la logistique les remet elle-même.';
CREATE INDEX bon_carburant_direction_idx ON vehicules.bon_carburant (direction_id, date_bon DESC) WHERE direction_id IS NOT NULL;

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('VEHICULES_BONS_ENTITE', 'VEHICULES', 'Suivre les bons de carburant de son entité et saisir ceux donnés au chauffeur', false);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('SECRETAIRE', 'Secrétaire',
     'Secrétariat d''une direction ou d''un service : saisit les bons de carburant donnés au chauffeur pour les véhicules de l''entité.',
     'SOCLE', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM socle.role r
JOIN socle.permission p ON p.code = 'VEHICULES_BONS_ENTITE'
WHERE r.code IN ('SECRETAIRE', 'CHEF_SERVICE', 'DIRECTEUR', 'DIRECTEUR_ADJOINT');
