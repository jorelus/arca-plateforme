-- Demandes d'intervention (INF-05, D-22 : forme simple) et maintenances (INF-06).

CREATE TABLE patrimoine.intervention (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bien_id             bigint REFERENCES patrimoine.bien (id),
    domaine             varchar(20) NOT NULL CHECK (domaine IN ('INFORMATIQUE', 'LOGISTIQUE')),
    demandeur_id        bigint NOT NULL REFERENCES socle.utilisateur (id),
    direction_id        bigint REFERENCES socle.direction (id),
    objet               varchar(150) NOT NULL,
    description         varchar(2000),
    urgente             boolean NOT NULL DEFAULT false,
    statut              varchar(20) NOT NULL DEFAULT 'OUVERTE'
                        CHECK (statut IN ('OUVERTE', 'EN_COURS', 'RESOLUE', 'ANNULEE')),
    pris_en_charge_par  bigint REFERENCES socle.utilisateur (id),
    resolution          varchar(2000),
    cloturee_le         timestamptz,
    cree_le             timestamptz NOT NULL DEFAULT now(),
    cree_par            bigint,
    modifie_le          timestamptz,
    modifie_par         bigint,
    version             integer NOT NULL DEFAULT 0,
    CONSTRAINT intervention_resolue CHECK (statut <> 'RESOLUE' OR resolution IS NOT NULL)
);
CREATE INDEX intervention_statut_idx ON patrimoine.intervention (domaine, statut);
CREATE INDEX intervention_demandeur_idx ON patrimoine.intervention (demandeur_id);
COMMENT ON COLUMN patrimoine.intervention.direction_id IS 'Entité du demandeur au moment de la demande.';

CREATE TABLE patrimoine.maintenance (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bien_id          bigint NOT NULL REFERENCES patrimoine.bien (id),
    intervention_id  bigint REFERENCES patrimoine.intervention (id),
    nature           varchar(20) NOT NULL CHECK (nature IN ('PREVENTIVE', 'CORRECTIVE')),
    date_debut       date NOT NULL,
    date_fin         date,
    prestataire      varchar(150),
    description      varchar(2000) NOT NULL,
    cout             numeric(14, 2) CHECK (cout >= 0),
    cree_le          timestamptz NOT NULL DEFAULT now(),
    cree_par         bigint,
    modifie_le       timestamptz,
    modifie_par      bigint,
    version          integer NOT NULL DEFAULT 0,
    CONSTRAINT maintenance_dates CHECK (date_fin IS NULL OR date_fin >= date_debut)
);
CREATE INDEX maintenance_bien_idx ON patrimoine.maintenance (bien_id);
COMMENT ON COLUMN patrimoine.maintenance.prestataire IS 'Vide = faite par le service lui-même ; sinon l''entreprise ou le technicien externe.';
