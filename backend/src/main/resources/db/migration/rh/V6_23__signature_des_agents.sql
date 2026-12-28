-- Orelus, 28 déc. 2026 : l'agent signe une fois, le jour de sa photo de badge ; la RH garde sa signature au dossier.
CREATE TABLE rh.signature_agent (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id         bigint      NOT NULL REFERENCES rh.agent (id),
    image            bytea       NOT NULL,
    motif            varchar(300),
    enregistree_le   timestamptz NOT NULL,
    enregistree_par  bigint,
    remplacee_le     timestamptz,
    CONSTRAINT signature_agent_taille CHECK (octet_length(image) <= 300000)
);
CREATE UNIQUE INDEX signature_agent_courante_uk ON rh.signature_agent (agent_id) WHERE remplacee_le IS NULL;
CREATE INDEX signature_agent_agent_idx ON rh.signature_agent (agent_id, enregistree_le);
COMMENT ON TABLE rh.signature_agent IS
    'Signatures enregistrées d''un agent ; une seule est en cours, les anciennes restent avec leurs dates.';
COMMENT ON COLUMN rh.signature_agent.image IS 'Image PNG tracée sur l''appareil de signature.';
COMMENT ON COLUMN rh.signature_agent.motif IS 'Raison du changement ; vide pour la première signature.';
COMMENT ON COLUMN rh.signature_agent.remplacee_le IS 'Fin d''usage ; vide pour la signature en cours.';

-- Une signature enregistrée ne change plus : elle peut seulement être remplacée, une fois.
CREATE FUNCTION rh.signature_agent_proteger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.remplacee_le IS NULL AND NEW.remplacee_le IS NOT NULL
       AND (NEW.id, NEW.agent_id, NEW.image, NEW.enregistree_le) = (OLD.id, OLD.agent_id, OLD.image, OLD.enregistree_le)
       AND (NEW.motif, NEW.enregistree_par) IS NOT DISTINCT FROM (OLD.motif, OLD.enregistree_par) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Une signature enregistrée ne change plus : % interdit', TG_OP USING ERRCODE = 'insufficient_privilege';
END;
$$;
CREATE TRIGGER signature_agent_protegee BEFORE UPDATE OR DELETE ON rh.signature_agent
    FOR EACH ROW EXECUTE FUNCTION rh.signature_agent_proteger();
