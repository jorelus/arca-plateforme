-- Le DGA ne décide rien en son nom (Orelus, 29 déc. 2026), voir V1_12 : il perd les décisions qui ne sont pas des affaires
-- courantes et ne signe les autres que sous la délégation du DG absent. Remplace la règle du 22 décembre (« l'un ou l'autre,
-- directement »). Ses décisions passées restent valables.
DELETE FROM socle.role_permission rp USING socle.role r, socle.permission p
WHERE rp.role_id = r.id AND rp.permission_id = p.id AND r.code = 'DGA'
  AND p.code IN ('RH_PRET_DECIDER', 'RH_POSTE_DECIDER', 'RH_FORMATION_DECIDER');

-- La réparation et l'intérim n'avaient pas de permission propre.
INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_INTERIM_DESIGNER',          'RH',        'Désigner qui assure l''intérim d''un responsable (DG)', true),
    ('VEHICULES_REPARATION_DECIDER', 'VEHICULES', 'Décider en dernier d''une réparation coûteuse (DG, ou DGA par délégation de signature)', true);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r CROSS JOIN socle.permission p
WHERE (r.code = 'DIRECTION_GENERALE' AND p.code IN ('RH_INTERIM_DESIGNER', 'VEHICULES_REPARATION_DECIDER'))
   OR (r.code = 'DGA' AND p.code IN ('VEHICULES_REPARATION_DECIDER', 'SOCLE_SIGNATURE_LIRE'));

-- Affaires courantes : le décret ne les définit pas ; ces deux-là sont notre lecture.
UPDATE socle.permission p SET signature_deleguee = v.nom
FROM (VALUES ('RH_CONGE_DECIDER',             'Congés'),
             ('VEHICULES_REPARATION_DECIDER', 'Réparations de véhicules')) AS v (code, nom)
WHERE p.code = v.code;

UPDATE socle.permission SET libelle = replace(libelle, '(DG ou DGA)',
        CASE WHEN signature_deleguee IS NULL THEN '(DG)' ELSE '(DG, ou DGA par délégation de signature)' END)
WHERE libelle LIKE '%(DG ou DGA)%';

UPDATE socle.role
SET description = 'Ne décide rien en son nom. Signe à la place du DG absent les affaires courantes que le DG lui délègue (page Délégation de signature). Portée : toute l''ARCA.'
WHERE code = 'DGA';

-- Le DG choisit lui-même son intérimaire, d'habitude un homologue du MEF : une personne sans compte dans SIGA.
ALTER TABLE rh.interim
    ADD COLUMN exterieur_nom      varchar(150),
    ADD COLUMN exterieur_fonction varchar(200),
    ADD COLUMN exterieur_acte     varchar(200),
    DROP CONSTRAINT interim_remplacant,
    ADD CONSTRAINT interim_remplacant CHECK (etat NOT IN ('DESIGNE', 'ACTIF') OR remplacant_id IS NOT NULL OR exterieur_nom IS NOT NULL),
    ADD CONSTRAINT interim_exterieur CHECK (exterieur_nom IS NULL OR (remplacant_id IS NULL AND exterieur_fonction IS NOT NULL));
COMMENT ON COLUMN rh.interim.exterieur_nom IS 'Intérimaire du DG venu d''une autre institution ; il n''a aucun accès à SIGA.';
COMMENT ON COLUMN rh.interim.exterieur_acte IS 'Référence de l''écrit qui le désigne (lettre, note…), facultative.';
