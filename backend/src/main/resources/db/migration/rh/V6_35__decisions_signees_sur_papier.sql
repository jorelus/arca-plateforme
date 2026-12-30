-- Pendant une absence du DG, son intérimaire venu d'une autre institution n'a aucun accès à SIGA : il signe sur papier et le
-- service concerné enregistre sa décision avec le document signé (Orelus, 29 déc. 2026). Même chose pour le ministre, seul à
-- décider d'un prêt interne du DG (Orelus, 30 déc. 2026).
CREATE TABLE rh.decision_papier (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    objet               varchar(20)  NOT NULL CHECK (objet IN ('CONGE', 'PRET', 'POSTE', 'PLAN_FORMATION', 'REPARATION')),
    objet_id            bigint       NOT NULL,
    interim_id          bigint       REFERENCES rh.interim (id),
    signataire_nom      varchar(150) NOT NULL,
    signataire_fonction varchar(200) NOT NULL,
    signee_le           date         NOT NULL,
    nom_fichier         varchar(255) NOT NULL,
    type_mime           varchar(100) NOT NULL,
    taille              bigint       NOT NULL CHECK (taille > 0),
    empreinte_sha256    varchar(64)  NOT NULL,
    chemin              varchar(300) NOT NULL UNIQUE,
    enregistree_par     bigint       NOT NULL REFERENCES socle.utilisateur (id),
    enregistree_le      timestamptz  NOT NULL
);
CREATE INDEX decision_papier_objet ON rh.decision_papier (objet, objet_id);
COMMENT ON TABLE rh.decision_papier IS 'Décisions signées sur papier par l''intérimaire extérieur du DG, ou par le ministre ; le document signé est obligatoire.';
COMMENT ON COLUMN rh.decision_papier.objet_id IS 'Demande décidée, dans la table de son module. Un plan de formation renvoyé puis soumis de nouveau a plusieurs décisions.';
COMMENT ON COLUMN rh.decision_papier.interim_id IS 'Vide quand le ministre a signé (prêt du DG).';
COMMENT ON COLUMN rh.decision_papier.signataire_nom IS 'Recopié de l''intérim : il reste exact si le DG change ensuite d''intérimaire.';

-- Nouveaux titres d'une décision, à côté du DG et du DGA : l'intérimaire du DG, et le ministre pour un prêt du DG.
ALTER TABLE rh.demande_conge ALTER COLUMN decision_titre TYPE varchar(7),
    DROP CONSTRAINT demande_conge_decision_titre_check,
    ADD CONSTRAINT demande_conge_decision_titre_check CHECK (decision_titre IN ('DG', 'DGA', 'INTERIM'));
ALTER TABLE rh.pret ALTER COLUMN decide_a TYPE varchar(8),
    DROP CONSTRAINT pret_decide_a_check,
    ADD CONSTRAINT pret_decide_a_check CHECK (decide_a IN ('DG', 'DGA', 'INTERIM', 'MINISTRE'));
ALTER TABLE rh.demande_poste ALTER COLUMN decide_a TYPE varchar(7),
    DROP CONSTRAINT demande_poste_decide_a_check,
    ADD CONSTRAINT demande_poste_decide_a_check CHECK (decide_a IN ('DG', 'DGA', 'INTERIM'));
ALTER TABLE rh.plan_formation ALTER COLUMN decide_a TYPE varchar(7),
    DROP CONSTRAINT plan_formation_decide_a_check,
    ADD CONSTRAINT plan_formation_decide_a_check CHECK (decide_a IN ('DG', 'DGA', 'INTERIM'));
ALTER TABLE rh.formation_prevue ALTER COLUMN approuvee_a TYPE varchar(7),
    DROP CONSTRAINT formation_prevue_approuvee_a_check,
    ADD CONSTRAINT formation_prevue_approuvee_a_check CHECK (approuvee_a IN ('DG', 'DGA', 'INTERIM'));
ALTER TABLE vehicules.demande_reparation ALTER COLUMN decidee_a TYPE varchar(7),
    DROP CONSTRAINT demande_reparation_decidee_a_check,
    ADD CONSTRAINT demande_reparation_decidee_a_check CHECK (decidee_a IN ('DG', 'DGA', 'INTERIM'));

-- Nom et fonction de l'intérimaire, plus longs que ceux d'un compte.
ALTER TABLE rh.etape_demande_conge ALTER COLUMN signataire TYPE varchar(400);
