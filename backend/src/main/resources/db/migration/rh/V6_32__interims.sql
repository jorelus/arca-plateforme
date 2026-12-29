-- Intérim d'un responsable en congé (Orelus, 29 déc. 2026 ; décret du 17 mai 2005 portant organisation de
-- l'administration centrale de l'État, art. 172) : le responsable propose son remplaçant avec sa demande, le DG ou
-- le DGA désigne, l'administrateur ouvre les accès. Les intérims à organiser se déduisent des congés accordés.
ALTER TABLE rh.demande_conge ADD COLUMN remplacant_propose_id bigint REFERENCES socle.utilisateur (id);
COMMENT ON COLUMN rh.demande_conge.remplacant_propose_id IS
    'Remplaçant que le responsable propose pour son absence ; la désignation est dans rh.interim.';

CREATE TABLE rh.interim (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_conge_id bigint       NOT NULL UNIQUE REFERENCES rh.demande_conge (id),
    etat             varchar(12)  NOT NULL
        CHECK (etat IN ('DESIGNE', 'ACTIF', 'SANS_INTERIM', 'TERMINE', 'ANNULE')),
    remplacant_id    bigint       REFERENCES socle.utilisateur (id),
    motif            varchar(500),
    decide_par       bigint       NOT NULL REFERENCES socle.utilisateur (id),
    decide_le        timestamptz  NOT NULL,
    active_par       bigint       REFERENCES socle.utilisateur (id),
    active_le        timestamptz,
    version          integer      NOT NULL DEFAULT 0,
    CONSTRAINT interim_remplacant CHECK (etat NOT IN ('DESIGNE', 'ACTIF') OR remplacant_id IS NOT NULL)
);
COMMENT ON TABLE rh.interim IS 'Décision d''intérim pour un congé accordé à un responsable ; l''historique est au journal d''audit.';
COMMENT ON COLUMN rh.interim.etat IS
    'DESIGNE : accès pas encore ouverts ; ACTIF : rôles donnés pour la période ; TERMINE : arrêté avant le retour ; ANNULE : congé annulé ou refusé.';

-- Rôles ouverts au remplaçant pour cet intérim : ce sont eux, et seulement eux, qu'on retire s'il s'arrête.
CREATE TABLE rh.interim_role (
    interim_id     bigint NOT NULL REFERENCES rh.interim (id),
    attribution_id bigint NOT NULL REFERENCES socle.utilisateur_role (id),
    PRIMARY KEY (interim_id, attribution_id)
);
