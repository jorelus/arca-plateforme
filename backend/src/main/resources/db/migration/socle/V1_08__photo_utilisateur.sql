-- Photo d'un agent (D-56), montrée sur la page « Organigramme de l'ARCA » pour les responsables
-- d'entité. Table à part : la fiche de l'agent se charge sans l'image. Une photo au plus par agent ;
-- l'interface la réduit (400 px, JPEG) avant l'envoi.
CREATE TABLE utilisateur_photo (
    utilisateur_id  bigint PRIMARY KEY REFERENCES utilisateur (id),
    contenu         bytea       NOT NULL,
    type_mime       varchar(20) NOT NULL CHECK (type_mime IN ('image/jpeg', 'image/png', 'image/webp')),
    modifiee_le     timestamptz NOT NULL DEFAULT now(),
    modifiee_par    bigint REFERENCES utilisateur (id),
    CONSTRAINT utilisateur_photo_taille CHECK (octet_length(contenu) <= 1048576)
);
COMMENT ON TABLE utilisateur_photo IS
    'Photo facultative d''un agent, posée par lui-même (Mon profil) ou par un administrateur. Visible des agents connectés.';
