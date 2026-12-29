-- Rôles à revoir après une mutation : l'agent garde ses rôles jusqu'à ce qu'un administrateur les vérifie.
ALTER TABLE utilisateur ADD COLUMN roles_a_revoir_depuis timestamptz;
ALTER TABLE utilisateur ADD COLUMN ancienne_direction_id bigint REFERENCES direction (id);
COMMENT ON COLUMN utilisateur.roles_a_revoir_depuis IS 'Date de la mutation dont les rôles ne sont pas encore vérifiés ; vide sinon';
COMMENT ON COLUMN utilisateur.ancienne_direction_id IS 'Entité quittée lors de cette mutation';
