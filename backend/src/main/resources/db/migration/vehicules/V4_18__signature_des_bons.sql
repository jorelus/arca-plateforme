-- Orelus, 28 déc. 2026 : la personne qui reçoit des bons signe dans SIGA, à l'écran ou avec son compte.
CREATE TABLE vehicules.signature_bons (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dotation_id     bigint REFERENCES vehicules.dotation_carburant (id),
    bon_id          bigint REFERENCES vehicules.bon_carburant (id),
    signataire      varchar(150) NOT NULL,
    agent_id        bigint,
    utilisateur_id  bigint,
    image           bytea,
    beneficiaire    varchar(300) NOT NULL,
    bons            text         NOT NULL,
    montant         bigint       NOT NULL,
    remis_par       varchar(150) NOT NULL,
    remis_par_id    bigint,
    signe_le        timestamptz  NOT NULL,
    CONSTRAINT signature_bons_une_remise CHECK (num_nonnulls(dotation_id, bon_id) = 1),
    CONSTRAINT signature_bons_preuve CHECK (num_nonnulls(image, utilisateur_id) = 1)
);
CREATE UNIQUE INDEX signature_bons_dotation_uk ON vehicules.signature_bons (dotation_id) WHERE dotation_id IS NOT NULL;
CREATE UNIQUE INDEX signature_bons_bon_uk ON vehicules.signature_bons (bon_id) WHERE bon_id IS NOT NULL;
COMMENT ON TABLE vehicules.signature_bons IS 'Reçu signé d''une remise de bons, tel qu''au moment de la signature.';
COMMENT ON COLUMN vehicules.signature_bons.agent_id IS 'Dossier RH du signataire (rh.agent), sans clé étrangère ; vide pour une personne extérieure.';
COMMENT ON COLUMN vehicules.signature_bons.utilisateur_id IS 'Compte avec lequel la personne a confirmé ; vide quand elle a signé à l''écran.';
COMMENT ON COLUMN vehicules.signature_bons.bons IS 'Bons reçus, par valeur, avec leurs numéros.';

-- Une signature ne se modifie ni ne se supprime, comme le journal d'audit.
CREATE FUNCTION vehicules.signature_bons_interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Une signature ne change plus : % interdit', TG_OP USING ERRCODE = 'insufficient_privilege';
END;
$$;
CREATE TRIGGER signature_bons_ajout_seul BEFORE UPDATE OR DELETE ON vehicules.signature_bons
    FOR EACH ROW EXECUTE FUNCTION vehicules.signature_bons_interdire_modification();

ALTER TABLE vehicules.dotation_carburant ADD COLUMN signee boolean NOT NULL DEFAULT false;
ALTER TABLE vehicules.bon_carburant ADD COLUMN signee boolean NOT NULL DEFAULT false;
ALTER TABLE vehicules.bon_carburant ADD COLUMN retire_par_id bigint;
COMMENT ON COLUMN vehicules.bon_carburant.retire_par_id IS
    'Dossier RH du chauffeur (rh.agent), sans clé étrangère ; vide pour une personne extérieure ou un ancien bon.';
CREATE INDEX bon_carburant_retire_par_idx ON vehicules.bon_carburant (retire_par_id) WHERE retire_par_id IS NOT NULL;

-- Une remise signée ne change plus : d'autres bons le même mois sont une nouvelle remise.
ALTER TABLE vehicules.dotation_carburant DROP CONSTRAINT dotation_carburant_uk;
DROP INDEX vehicules.dotation_carburant_agent_uk;
DROP INDEX vehicules.dotation_carburant_conseil_uk;
CREATE UNIQUE INDEX dotation_carburant_uk ON vehicules.dotation_carburant (mois, direction_id)
    WHERE direction_id IS NOT NULL AND NOT signee;
CREATE UNIQUE INDEX dotation_carburant_agent_uk ON vehicules.dotation_carburant (mois, agent_id)
    WHERE agent_id IS NOT NULL AND NOT signee;
CREATE UNIQUE INDEX dotation_carburant_conseil_uk ON vehicules.dotation_carburant (mois, lower(membre_conseil))
    WHERE membre_conseil IS NOT NULL AND NOT signee;
