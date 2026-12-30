-- Le DGA ne signe que si le DG le lui délègue (Orelus, 29 déc. 2026). Décret du 17 mai 2005 portant organisation de
-- l'administration centrale de l'État : aucun article ne lui donne de pouvoirs (l'art. 164 ne le cite pas), il ne décide donc
-- rien en son nom. Reste la délégation de signature (art. 167 à 170) : pendant une absence du DG, pour les affaires courantes,
-- écrite, personnelle, avec un objet et une durée, publiée au Journal officiel, retirable à tout moment.

ALTER TABLE permission ADD COLUMN signature_deleguee varchar(120);
COMMENT ON COLUMN permission.signature_deleguee IS
    'Rempli : affaire courante que le DG peut faire signer au DGA pendant son absence ; c''est le nom montré au DG. '
    'Le rôle DGA n''exerce cette permission que sous une délégation en cours.';

CREATE TABLE delegation_signature (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    permission_id    bigint       NOT NULL REFERENCES permission (id),
    beneficiaire_id  bigint       NOT NULL REFERENCES utilisateur (id),
    date_debut       date         NOT NULL,
    date_fin         date         NOT NULL,
    absence          varchar(200) NOT NULL,
    publication      varchar(200) NOT NULL,
    precisions       varchar(500),
    accordee_par     bigint       NOT NULL REFERENCES utilisateur (id),
    accordee_le      timestamptz  NOT NULL,
    retiree_par      bigint       REFERENCES utilisateur (id),
    retiree_le       timestamptz,
    CONSTRAINT delegation_signature_periode CHECK (date_fin >= date_debut),
    CONSTRAINT delegation_signature_retrait CHECK ((retiree_par IS NULL) = (retiree_le IS NULL))
);
CREATE INDEX delegation_signature_permission ON delegation_signature (permission_id) WHERE retiree_le IS NULL;
COMMENT ON TABLE delegation_signature IS 'Signature du DG déléguée au DGA ; une ligne retirée ou échue reste, pour l''historique.';
COMMENT ON COLUMN delegation_signature.beneficiaire_id IS 'La délégation est personnelle (art. 169.1) : elle ne passe pas au DGA suivant.';
COMMENT ON COLUMN delegation_signature.date_fin IS 'Dernier jour compris ; la durée est obligatoire (art. 169).';
COMMENT ON COLUMN delegation_signature.absence IS 'Absence ou empêchement du DG (art. 167).';
COMMENT ON COLUMN delegation_signature.publication IS 'Numéro et date du Journal officiel, Le Moniteur (art. 169.2).';

-- Vrai si ce compte exerce la permission par ce rôle ce jour : toujours, sauf le DGA pour une signature non déléguée.
CREATE FUNCTION role_exerce(code_role varchar, permission bigint, compte bigint, jour date) RETURNS boolean
    LANGUAGE sql STABLE AS $$
    SELECT code_role <> 'DGA'
        OR NOT EXISTS (SELECT 1 FROM socle.permission p WHERE p.id = permission AND p.signature_deleguee IS NOT NULL)
        OR EXISTS (SELECT 1 FROM socle.delegation_signature s
                   WHERE s.permission_id = permission AND s.beneficiaire_id = compte AND s.retiree_le IS NULL
                     AND s.date_debut <= jour AND s.date_fin >= jour)
$$;

INSERT INTO permission (code, module, libelle, sensible) VALUES
    ('SOCLE_SIGNATURE_DELEGUER', 'SOCLE', 'Déléguer sa signature au DGA, ou la retirer (DG seulement)', true),
    ('SOCLE_SIGNATURE_LIRE',     'SOCLE', 'Voir la délégation de signature du DG', false);

-- Le rôle DGA est créé plus loin par la RH : sa lecture lui est donnée en V6_34.
INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r CROSS JOIN permission p
WHERE (r.code = 'DIRECTION_GENERALE' AND p.code IN ('SOCLE_SIGNATURE_DELEGUER', 'SOCLE_SIGNATURE_LIRE'))
   OR (r.code = 'AUDITEUR_INTERNE' AND p.code = 'SOCLE_SIGNATURE_LIRE');
