-- Schéma du socle commun. Les tables arrivent dans les migrations suivantes.
-- Convention de numérotation (un seul historique Flyway pour tous les modules) :
--   V1_xx socle, V2_xx agrement, V3_xx stock, V4_xx vehicules,
--   V5_xx patrimoine, V6_xx rh, V7_xx archives.
CREATE SCHEMA IF NOT EXISTS socle;
COMMENT ON SCHEMA socle IS 'Socle commun : organigramme, utilisateurs, rôles, audit, notifications';
