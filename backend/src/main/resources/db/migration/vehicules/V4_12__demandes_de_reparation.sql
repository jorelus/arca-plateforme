-- Demandes de réparation (Orelus, 23 déc. 2026) : demande, avis et devis de la logistique, validation selon le montant,
-- garage, retour. La réparation elle-même reste un entretien du véhicule : son coût ne se compte qu'une fois.

-- Montants réglables, vides au départ : toute réparation passe alors par le directeur administratif.
ALTER TABLE vehicules.parametres
    ADD COLUMN reparation_limite_logistique numeric(14, 2) CHECK (reparation_limite_logistique >= 0),
    ADD COLUMN reparation_limite_dab numeric(14, 2) CHECK (reparation_limite_dab >= 0),
    ADD CONSTRAINT parametres_limites_reparation CHECK (reparation_limite_dab >= reparation_limite_logistique);

CREATE TABLE vehicules.demande_reparation (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id   bigint NOT NULL REFERENCES vehicules.vehicule (id),
    demandeur_id  bigint NOT NULL REFERENCES socle.utilisateur (id),
    date_demande  date NOT NULL,
    probleme      varchar(2000) NOT NULL,
    immobilise    boolean NOT NULL DEFAULT false,
    incident_id   bigint REFERENCES vehicules.incident_vehicule (id) ON DELETE SET NULL,
    signalement_id bigint REFERENCES vehicules.signalement_vehicule (id) ON DELETE SET NULL,
    statut        varchar(20) NOT NULL CHECK (statut IN ('DEMANDEE', 'A_VALIDER_DAB', 'A_VALIDER_DG', 'VALIDEE', 'EN_REPARATION',
                                                         'TERMINEE', 'REFUSEE', 'ANNULEE')),
    limite_logistique numeric(14, 2),
    limite_dab    numeric(14, 2),
    garage        varchar(150),
    travaux       varchar(2000),
    devis         numeric(14, 2) CHECK (devis >= 0),
    reservee_par  bigint REFERENCES socle.utilisateur (id),
    decidee_a     varchar(3) CHECK (decidee_a IN ('DG', 'DGA')),
    entretien_id  bigint UNIQUE REFERENCES vehicules.entretien_vehicule (id),
    cree_le       timestamptz NOT NULL DEFAULT now(),
    cree_par      bigint,
    modifie_le    timestamptz,
    modifie_par   bigint,
    version       integer NOT NULL DEFAULT 0,
    CONSTRAINT reparation_evaluee CHECK (statut IN ('DEMANDEE', 'REFUSEE', 'ANNULEE') OR (devis IS NOT NULL AND garage IS NOT NULL)),
    CONSTRAINT reparation_au_garage CHECK ((statut IN ('EN_REPARATION', 'TERMINEE')) = (entretien_id IS NOT NULL))
);
-- Une seule demande ouverte par véhicule.
CREATE UNIQUE INDEX demande_reparation_ouverte ON vehicules.demande_reparation (vehicule_id)
    WHERE statut NOT IN ('TERMINEE', 'REFUSEE', 'ANNULEE');
CREATE INDEX demande_reparation_date ON vehicules.demande_reparation (date_demande DESC);
COMMENT ON COLUMN vehicules.demande_reparation.limite_logistique IS 'Limites en vigueur au dépôt : les changer ensuite ne touche pas la demande.';

CREATE TABLE vehicules.etape_reparation (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id  bigint NOT NULL REFERENCES vehicules.demande_reparation (id),
    nature      varchar(25) NOT NULL,
    auteur_id   bigint NOT NULL REFERENCES socle.utilisateur (id),
    date_etape  timestamptz NOT NULL,
    commentaire varchar(1000)
);
CREATE INDEX etape_reparation_idx ON vehicules.etape_reparation (demande_id);

CREATE TABLE vehicules.fichier_reparation (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demande_id  bigint NOT NULL REFERENCES vehicules.demande_reparation (id),
    categorie   varchar(10) NOT NULL CHECK (categorie IN ('PHOTO', 'DEVIS', 'FACTURE')),
    nom         varchar(255) NOT NULL,
    type_mime   varchar(100) NOT NULL,
    taille      bigint NOT NULL,
    empreinte   varchar(64) NOT NULL,
    chemin      varchar(500) NOT NULL,
    cree_le     timestamptz NOT NULL DEFAULT now(),
    cree_par    bigint,
    modifie_le  timestamptz,
    modifie_par bigint,
    version     integer NOT NULL DEFAULT 0
);
CREATE INDEX fichier_reparation_idx ON vehicules.fichier_reparation (demande_id);
