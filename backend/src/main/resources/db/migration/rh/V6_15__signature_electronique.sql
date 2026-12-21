-- Signature électronique des avis de congé (Orelus, 21 déc. 2026) : le signataire confirme avec son mot
-- de passe ou son code de double authentification ; on garde son nom et sa fonction à la date de la
-- signature, et un code de vérification imprimé sur la feuille de congé.
ALTER TABLE rh.etape_demande_conge ADD COLUMN signataire varchar(300);
ALTER TABLE rh.etape_demande_conge ADD COLUMN code_verification varchar(9);
CREATE INDEX etape_demande_conge_code_idx ON rh.etape_demande_conge (code_verification)
    WHERE code_verification IS NOT NULL;
