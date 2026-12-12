-- Avis quotidiens à la RH (Orelus, 12 déc. 2026) : retours de congé et anniversaires.
-- Un avis n'est envoyé qu'une fois par objet et par jour, même si la tâche repasse.
CREATE TABLE rh.avis_envoye (
    nature   VARCHAR(30) NOT NULL,
    objet_id BIGINT      NOT NULL,
    jour     DATE        NOT NULL,
    PRIMARY KEY (nature, objet_id, jour)
);
