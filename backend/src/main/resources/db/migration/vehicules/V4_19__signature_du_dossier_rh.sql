-- Orelus, 28 déc. 2026 : la signature du dossier RH sert à la réception des bons.
-- Avec un compte, SIGA l'appose ; à l'écran, celui qui remet la compare à celle que l'agent vient de tracer.
ALTER TABLE vehicules.signature_bons DROP CONSTRAINT signature_bons_preuve;
ALTER TABLE vehicules.signature_bons ADD CONSTRAINT signature_bons_preuve CHECK (num_nonnulls(image, utilisateur_id) >= 1);
ALTER TABLE vehicules.signature_bons ADD COLUMN signature_rh_id bigint;
ALTER TABLE vehicules.signature_bons ADD COLUMN comparaison varchar(12) CHECK (comparaison IN ('CONFORME', 'A_VERIFIER'));
ALTER TABLE vehicules.signature_bons ADD COLUMN motif_doute varchar(500);
ALTER TABLE vehicules.signature_bons ADD CONSTRAINT signature_bons_doute_motive
    CHECK ((comparaison IS NOT DISTINCT FROM 'A_VERIFIER') = (motif_doute IS NOT NULL));
COMMENT ON COLUMN vehicules.signature_bons.image IS
    'Signature tracée à l''écran, ou celle du dossier RH apposée quand la personne a confirmé avec son compte.';
COMMENT ON COLUMN vehicules.signature_bons.signature_rh_id IS
    'Signature du dossier RH apposée ou comparée (rh.signature_agent), sans clé étrangère ; vide si l''agent n''en avait pas.';
COMMENT ON COLUMN vehicules.signature_bons.comparaison IS 'Avis de celui qui remet ; vide sans signature au dossier ou avec un compte.';
COMMENT ON COLUMN vehicules.signature_bons.motif_doute IS 'Pourquoi les bons ont été remis malgré le doute.';

ALTER TABLE vehicules.dotation_carburant ADD COLUMN signature_a_verifier boolean NOT NULL DEFAULT false;
ALTER TABLE vehicules.bon_carburant ADD COLUMN signature_a_verifier boolean NOT NULL DEFAULT false;
