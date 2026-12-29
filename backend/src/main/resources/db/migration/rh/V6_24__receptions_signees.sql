-- Orelus, 28 déc. 2026 : la réception d'un bien ou d'articles du stock se signe comme celle des bons.
CREATE TABLE rh.reception_signee (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    objet            varchar(30)  NOT NULL,
    objet_id         bigint       NOT NULL,
    signataire       varchar(150) NOT NULL,
    agent_id         bigint       REFERENCES rh.agent (id),
    utilisateur_id   bigint,
    image            bytea,
    signature_rh_id  bigint       REFERENCES rh.signature_agent (id),
    comparaison      varchar(12)  CHECK (comparaison IN ('CONFORME', 'A_VERIFIER')),
    motif_doute      varchar(500),
    beneficiaire     varchar(300) NOT NULL,
    contenu          text         NOT NULL,
    remis_par        varchar(150) NOT NULL,
    remis_par_id     bigint,
    signe_le         timestamptz  NOT NULL,
    CONSTRAINT reception_signee_uk UNIQUE (objet, objet_id),
    CONSTRAINT reception_signee_preuve CHECK (num_nonnulls(image, utilisateur_id) >= 1),
    CONSTRAINT reception_signee_doute_motive CHECK ((comparaison IS NOT DISTINCT FROM 'A_VERIFIER') = (motif_doute IS NOT NULL))
);
COMMENT ON TABLE rh.reception_signee IS 'Reçus signés des remises du Stock et du Patrimoine, tels qu''au moment de la signature.';
COMMENT ON COLUMN rh.reception_signee.objet IS 'Sorte de remise, donnée par le module qui remet (RemisesASigner.objet).';
COMMENT ON COLUMN rh.reception_signee.agent_id IS 'Dossier du signataire ; vide pour une personne extérieure ou un compte sans dossier.';
COMMENT ON COLUMN rh.reception_signee.signature_rh_id IS 'Signature du dossier apposée ou comparée ; vide si l''agent n''en avait pas.';

-- Une signature ne se modifie ni ne se supprime, comme le journal d'audit.
CREATE FUNCTION rh.reception_signee_interdire_modification() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Une signature ne change plus : % interdit', TG_OP USING ERRCODE = 'insufficient_privilege';
END;
$$;
CREATE TRIGGER reception_signee_ajout_seul BEFORE UPDATE OR DELETE ON rh.reception_signee
    FOR EACH ROW EXECUTE FUNCTION rh.reception_signee_interdire_modification();
