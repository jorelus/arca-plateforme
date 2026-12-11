-- Dossier du personnel complété (Orelus, 10 déc. 2026) : statut « consultant », niveau d'étude,
-- photo de l'agent et pièces d'état civil.

-- Consultant : travaille sur contrat de prestation, hors du statut de la fonction publique.
ALTER TABLE rh.agent DROP CONSTRAINT agent_statut_emploi_check;
ALTER TABLE rh.agent ADD CONSTRAINT agent_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
ALTER TABLE rh.periode_service DROP CONSTRAINT periode_service_statut_emploi_check;
ALTER TABLE rh.periode_service ADD CONSTRAINT periode_service_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
ALTER TABLE rh.droit_conge DROP CONSTRAINT droit_conge_statut_emploi_check;
ALTER TABLE rh.droit_conge ADD CONSTRAINT droit_conge_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
-- Congé annuel du consultant « selon le contrat de chacun » (Orelus) : 0 jour par défaut, la RH saisit
-- dans le dossier les jours par exercice prévus au contrat.
INSERT INTO rh.droit_conge (type_conge_id, statut_emploi, annees_min, jours)
SELECT id, 'CONSULTANT', 0, 0 FROM rh.type_conge WHERE code = 'ANNUEL';
ALTER TABLE rh.agent ADD COLUMN conge_annuel_contrat integer
    CHECK (conge_annuel_contrat IS NULL OR conge_annuel_contrat BETWEEN 0 AND 60);
COMMENT ON COLUMN rh.agent.conge_annuel_contrat IS
    'Jours ouvrables de congé annuel par exercice prévus au contrat ; ne sert que pour un consultant.';

-- Niveau d'étude le plus élevé atteint, et le diplôme ou domaine correspondant.
ALTER TABLE rh.agent
    ADD COLUMN niveau_etude varchar(20) CHECK (niveau_etude IN ('FONDAMENTAL', 'SECONDAIRE', 'TECHNIQUE',
                                                                 'LICENCE', 'MASTER', 'DOCTORAT')),
    ADD COLUMN diplome varchar(200);
COMMENT ON COLUMN rh.agent.niveau_etude IS 'Niveau d''étude le plus élevé : fondamental, secondaire (bac), technique ou professionnel, licence, master (maîtrise), doctorat.';
COMMENT ON COLUMN rh.agent.diplome IS 'Intitulé du diplôme le plus élevé ou domaine d''études.';

-- Pièces : le dossier garde TOUT ce qui concerne l'agent (Orelus, 11 déc.) : état civil, diplômes, CV,
-- actes de carrière, attestations, lettres et courriers, avis disciplinaires, certificats médicaux.
ALTER TABLE rh.piece_jointe DROP CONSTRAINT piece_jointe_categorie_check;
ALTER TABLE rh.piece_jointe ALTER COLUMN categorie TYPE varchar(30);
ALTER TABLE rh.piece_jointe ADD CONSTRAINT piece_jointe_categorie_check
    CHECK (categorie IN ('IDENTITE', 'ACTE_NAISSANCE', 'DIPLOME', 'CV', 'CONTRAT', 'NOMINATION', 'AFFECTATION',
                         'EVALUATION', 'FORMATION', 'ATTESTATION', 'CORRESPONDANCE', 'DISCIPLINE', 'MEDICAL',
                         'CONGE', 'AUTRE'));
-- Date et référence du document (une lettre n° DRH/2026/045 du 3 mars, par exemple).
ALTER TABLE rh.piece_jointe
    ADD COLUMN date_document date,
    ADD COLUMN reference varchar(100);

-- Photo du dossier : aussi pour les agents sans compte. Une au plus ; l'interface la réduit avant l'envoi.
CREATE TABLE rh.agent_photo (
    agent_id      bigint PRIMARY KEY REFERENCES rh.agent (id),
    contenu       bytea       NOT NULL,
    type_mime     varchar(20) NOT NULL CHECK (type_mime IN ('image/jpeg', 'image/png', 'image/webp')),
    modifiee_le   timestamptz NOT NULL DEFAULT now(),
    modifiee_par  bigint,
    CONSTRAINT agent_photo_taille CHECK (octet_length(contenu) <= 1048576)
);
COMMENT ON TABLE rh.agent_photo IS 'Photo du dossier du personnel, posée par un gestionnaire RH.';
