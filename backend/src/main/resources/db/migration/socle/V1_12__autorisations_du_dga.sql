-- Pouvoirs du directeur général adjoint (Orelus, 29 déc. 2026) : ils viennent uniquement si le DG l'autorise.
-- Décret du 17 mai 2005 portant organisation de l'administration centrale de l'État : la délégation est expresse, précise
-- son objet et ses limites et dure tant qu'elle n'est pas rapportée (art. 163.2 et 163.3) ; elle vise la fonction, pas la
-- personne (art. 165) : l'autorisation s'attache donc au rôle DGA, pas à un compte.

ALTER TABLE permission ADD COLUMN autorisation_dg varchar(120);
COMMENT ON COLUMN permission.autorisation_dg IS
    'Rempli : le rôle DGA n''exerce cette permission que si le DG l''autorise ; c''est le nom du pouvoir montré au DG.';

CREATE TABLE autorisation_dga (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    permission_id  bigint      NOT NULL REFERENCES permission (id),
    date_debut     date        NOT NULL,
    date_fin       date,
    limites        varchar(500) NOT NULL,
    accordee_par   bigint      NOT NULL REFERENCES utilisateur (id),
    accordee_le    timestamptz NOT NULL,
    retiree_par    bigint      REFERENCES utilisateur (id),
    retiree_le     timestamptz,
    CONSTRAINT autorisation_dga_periode CHECK (date_fin IS NULL OR date_fin >= date_debut),
    CONSTRAINT autorisation_dga_retrait CHECK ((retiree_par IS NULL) = (retiree_le IS NULL))
);
CREATE INDEX autorisation_dga_permission ON autorisation_dga (permission_id) WHERE retiree_le IS NULL;
COMMENT ON TABLE autorisation_dga IS 'Pouvoirs que le DG donne au DGA ; une ligne retirée ou échue reste, pour l''historique.';
COMMENT ON COLUMN autorisation_dga.limites IS 'Toujours écrites (art. 163.3) ; « Aucune » si le DG n''en fixe pas.';
COMMENT ON COLUMN autorisation_dga.date_fin IS 'Dernier jour compris ; vide : jusqu''au retrait par le DG.';

-- Vrai si le rôle exerce la permission ce jour : toujours, sauf un pouvoir du DGA que le DG n'a pas autorisé.
CREATE FUNCTION role_exerce(code_role varchar, permission bigint, jour date) RETURNS boolean
    LANGUAGE sql STABLE AS $$
    SELECT code_role <> 'DGA'
        OR NOT EXISTS (SELECT 1 FROM socle.permission p WHERE p.id = permission AND p.autorisation_dg IS NOT NULL)
        OR EXISTS (SELECT 1 FROM socle.autorisation_dga a
                   WHERE a.permission_id = permission AND a.retiree_le IS NULL
                     AND a.date_debut <= jour AND (a.date_fin IS NULL OR a.date_fin >= jour))
$$;

INSERT INTO permission (code, module, libelle, sensible) VALUES
    ('SOCLE_DGA_AUTORISER', 'SOCLE', 'Autoriser le DGA à décider, ou retirer cette autorisation (DG seulement)', true),
    ('SOCLE_DGA_LIRE',      'SOCLE', 'Voir les pouvoirs que le DG a donnés au DGA', false);

-- Le rôle DGA est créé plus loin par la RH : sa lecture lui est donnée en V6_34.
INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r CROSS JOIN permission p
WHERE (r.code = 'DIRECTION_GENERALE' AND p.code IN ('SOCLE_DGA_AUTORISER', 'SOCLE_DGA_LIRE'))
   OR (r.code = 'AUDITEUR_INTERNE' AND p.code = 'SOCLE_DGA_LIRE');
