-- Réception d'un véhicule à l'ARCA (Orelus, 28 déc. 2026 : tout véhicule est enregistré pour tout usage, réception
-- comprise). Vide pour les véhicules enregistrés avant cette version. Le compteur à l'arrivée est le relevé INITIAL.
ALTER TABLE vehicules.vehicule
    ADD COLUMN mode_acquisition varchar(20) CHECK (mode_acquisition IN ('ACHAT', 'DON', 'TRANSFERT', 'DEJA_AU_PARC')),
    ADD COLUMN date_reception date,
    ADD COLUMN etat_reception varchar(10) CHECK (etat_reception IN ('NEUF', 'BON', 'MOYEN', 'MAUVAIS')),
    ADD COLUMN recu_par_id bigint,
    ADD COLUMN plaque_en_attente boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT vehicule_reception_complete CHECK (mode_acquisition IS NULL OR mode_acquisition = 'DEJA_AU_PARC'
        OR (date_reception IS NOT NULL AND etat_reception IS NOT NULL AND recu_par_id IS NOT NULL)),
    ADD CONSTRAINT vehicule_sans_plaque_a_un_chassis CHECK (NOT plaque_en_attente OR numero_chassis IS NOT NULL);
COMMENT ON COLUMN vehicules.vehicule.mode_acquisition IS 'DEJA_AU_PARC : le véhicule était à l''ARCA avant SIGA, sa réception peut rester vide.';
COMMENT ON COLUMN vehicules.vehicule.recu_par_id IS 'Dossier RH (rh.agent), sans clé étrangère ; le service vérifie l''agent.';
COMMENT ON COLUMN vehicules.vehicule.plaque_en_attente IS 'Véhicule reçu avant sa plaque : immatriculation porte un repère tiré du châssis.';

-- Procès-verbal ou bon de livraison, scanné ou photographié.
CREATE TABLE vehicules.fichier_reception (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id bigint NOT NULL REFERENCES vehicules.vehicule (id),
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
CREATE INDEX fichier_reception_vehicule_idx ON vehicules.fichier_reception (vehicule_id);
