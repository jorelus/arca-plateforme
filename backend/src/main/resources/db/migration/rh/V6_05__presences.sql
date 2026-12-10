-- Présences et absences (RH-03, D-36) : saisie dans l'application, ou import du fichier d'une pointeuse.
-- Une ligne par agent et par jour. Un congé accordé n'a pas besoin de ligne : la feuille du jour le montre.

CREATE TABLE rh.presence (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id       bigint NOT NULL REFERENCES rh.agent (id),
    date           date NOT NULL,
    statut         varchar(25) NOT NULL CHECK (statut IN ('PRESENT', 'RETARD', 'ABSENCE_JUSTIFIEE',
                                                          'ABSENCE_NON_JUSTIFIEE', 'MISSION', 'FORMATION')),
    heure_arrivee  time,
    heure_depart   time,
    motif          varchar(300),
    source         varchar(15) NOT NULL CHECK (source IN ('SAISIE', 'POINTEUSE')),
    cree_le        timestamptz NOT NULL DEFAULT now(),
    cree_par       bigint,
    modifie_le     timestamptz,
    modifie_par    bigint,
    version        integer NOT NULL DEFAULT 0,
    UNIQUE (agent_id, date),
    CHECK (heure_depart IS NULL OR heure_arrivee IS NULL OR heure_depart >= heure_arrivee)
);
CREATE INDEX presence_date_idx ON rh.presence (date);

INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_PRESENCE_SAISIR',    'RH', 'Saisir ou importer les présences et absences', false),
    ('RH_PRESENCE_CONSULTER', 'RH', 'Consulter les présences et absences des agents de son périmètre', false);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r JOIN socle.permission p
  ON (r.code = 'GESTIONNAIRE_RH' AND p.code IN ('RH_PRESENCE_SAISIR', 'RH_PRESENCE_CONSULTER'))
  OR (r.code IN ('CHEF_SERVICE', 'DIRECTEUR') AND p.code = 'RH_PRESENCE_CONSULTER');
