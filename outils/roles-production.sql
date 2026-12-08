-- Rôles PostgreSQL recommandés en production (à exécuter par un superutilisateur, une fois).
-- Le propriétaire des tables (arca_proprietaire) n'est utilisé que par les migrations Flyway ;
-- l'application se connecte avec arca_application, qui ne peut qu'AJOUTER au journal d'audit
-- (en plus du déclencheur qui refuse UPDATE, DELETE et TRUNCATE).
--
-- Remplacer les mots de passe avant exécution.

CREATE ROLE arca_proprietaire LOGIN PASSWORD 'a-remplacer';
CREATE ROLE arca_application  LOGIN PASSWORD 'a-remplacer';
CREATE DATABASE arca OWNER arca_proprietaire;

\connect arca
SET ROLE arca_proprietaire;
CREATE SCHEMA IF NOT EXISTS socle;
GRANT USAGE ON SCHEMA socle TO arca_application;

-- Après la première migration (lancée avec arca_proprietaire) :
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA socle TO arca_application;
REVOKE UPDATE, DELETE, TRUNCATE ON socle.journal_audit FROM arca_application;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA socle TO arca_application;
GRANT EXECUTE ON FUNCTION socle.creer_partition_audit(date) TO arca_application;
ALTER DEFAULT PRIVILEGES IN SCHEMA socle GRANT SELECT, INSERT, UPDATE ON TABLES TO arca_application;
ALTER DEFAULT PRIVILEGES IN SCHEMA socle GRANT USAGE ON SEQUENCES TO arca_application;
