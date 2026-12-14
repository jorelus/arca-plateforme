-- Matricule attribué par la plateforme (Orelus, 14 déc. 2026) : 3 lettres du nom, initiale du
-- prénom et numéro de cette séquence (PIEM-00012), sans doublon, le même sur le badge et dans tous les dossiers de l'agent. Les matricules déjà
-- saisis (reprise du personnel en poste) sont conservés.
CREATE SEQUENCE rh.matricule_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
