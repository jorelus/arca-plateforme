-- Droits à la DRH (Orelus, 11 déc. 2026) : « seul le DRH peut supprimer, ses chefs de service peuvent
-- modifier, ou on peut demander l'autorisation de ces responsables pour le faire ».
--   Directeur des ressources humaines : tout, et lui seul supprime.
--   Chef de service RH : crée et modifie, valide les demandes de modification.
--   Gestionnaire RH : crée et ajoute ; une modification de sa part est une demande à valider.

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_DOSSIER_MODIFIER', 'RH', 'Modifier un dossier du personnel existant (identité, carrière, compte, soldes, clôture d''un départ)', true),
    ('RH_DOSSIER_SUPPRIMER', 'RH', 'Supprimer ou retirer dans le module RH (période, pièce, photo, départ, paramètres)', true),
    ('RH_MODIFICATION_PROPOSER', 'RH', 'Demander une modification de dossier, soumise à l''accord d''un responsable RH', true),
    ('RH_MODIFICATION_VALIDER', 'RH', 'Accepter ou refuser les demandes de modification de dossier', true);

INSERT INTO socle.role (code, libelle, description, module, systeme, exige_2fa) VALUES
    ('DIRECTEUR_RH', 'Directeur des ressources humaines',
     'Dirige la DRH : tous les droits du module RH ; seul à pouvoir supprimer. Portée habituelle : toute l''ARCA.',
     'RH', true, false),
    ('CHEF_SERVICE_RH', 'Chef de service RH',
     'Chef d''un service de la DRH : crée et modifie les dossiers, valide les demandes de modification des '
     || 'gestionnaires RH ; ne supprime pas. Portée habituelle : toute l''ARCA.',
     'RH', true, false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
    ON (r.code = 'DIRECTEUR_RH' AND p.code IN ('RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER', 'RH_DOSSIER_MODIFIER',
            'RH_DOSSIER_SUPPRIMER', 'RH_MODIFICATION_VALIDER', 'RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_CONTROLER',
            'RH_CONGE_PARAMETRER', 'RH_PRESENCE_SAISIR', 'RH_PRESENCE_CONSULTER'))
    OR (r.code = 'CHEF_SERVICE_RH' AND p.code IN ('RH_DOSSIER_LIRE', 'RH_DOSSIER_GERER', 'RH_DOSSIER_MODIFIER',
            'RH_MODIFICATION_VALIDER', 'RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_CONTROLER', 'RH_PRESENCE_SAISIR',
            'RH_PRESENCE_CONSULTER'))
    OR (r.code = 'GESTIONNAIRE_RH' AND p.code = 'RH_MODIFICATION_PROPOSER');

-- Le gestionnaire RH ne paramètre plus les congés (les paramètres se modifient et se suppriment).
DELETE FROM socle.role_permission rp
USING socle.role r, socle.permission p
WHERE rp.role_id = r.id AND rp.permission_id = p.id AND r.code = 'GESTIONNAIRE_RH' AND p.code = 'RH_CONGE_PARAMETRER';
UPDATE socle.role
SET description = 'Tient les dossiers du personnel (création, pièces), les congés et les présences ; ses '
                  || 'modifications de dossier sont soumises au DRH ou à un chef de service RH. Portée habituelle : toute l''ARCA.'
WHERE code = 'GESTIONNAIRE_RH';

-- Demandes de modification d'un gestionnaire RH : rien ne change dans le dossier avant l'accord.
CREATE TABLE rh.demande_modification (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id      bigint      NOT NULL REFERENCES rh.agent (id),
    nature        varchar(20) NOT NULL CHECK (nature IN ('DOSSIER', 'PERIODE')),
    periode_id    bigint      REFERENCES rh.periode_service (id) ON DELETE CASCADE,
    contenu       jsonb       NOT NULL,
    motif         varchar(500),
    statut        varchar(20) NOT NULL DEFAULT 'EN_ATTENTE' CHECK (statut IN ('EN_ATTENTE', 'ACCEPTEE', 'REFUSEE')),
    demandee_par  bigint      NOT NULL REFERENCES socle.utilisateur (id),
    demandee_le   timestamptz NOT NULL DEFAULT now(),
    decidee_par   bigint      REFERENCES socle.utilisateur (id),
    decidee_le    timestamptz,
    motif_refus   varchar(500),
    CHECK (nature <> 'PERIODE' OR periode_id IS NOT NULL)
);
CREATE INDEX demande_modification_attente_idx ON rh.demande_modification (statut, demandee_le);
COMMENT ON TABLE rh.demande_modification IS
    'Modification de dossier demandée par un gestionnaire RH, appliquée seulement si le DRH ou un chef de service RH l''accepte.';
