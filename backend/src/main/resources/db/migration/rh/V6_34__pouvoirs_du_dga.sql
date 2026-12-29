-- Le DGA ne décide que si le DG l'autorise (Orelus, 29 déc. 2026), voir V1_12. Remplace la règle du 22 décembre (« l'un ou
-- l'autre, directement »). Aucune autorisation n'est créée ici : le DGA attend celle du DG. Ses décisions passées restent.

-- La réparation et l'intérim n'avaient pas de permission propre : ils en ont besoin pour être autorisés à part.
INSERT INTO socle.permission (code, module, libelle, sensible) VALUES
    ('RH_INTERIM_DESIGNER',          'RH',        'Désigner qui assure l''intérim d''un responsable (DG, ou DGA autorisé)', true),
    ('VEHICULES_REPARATION_DECIDER', 'VEHICULES', 'Décider en dernier d''une réparation coûteuse (DG, ou DGA autorisé)', true);

INSERT INTO socle.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM socle.role r CROSS JOIN socle.permission p
WHERE (r.code IN ('DIRECTION_GENERALE', 'DGA') AND p.code IN ('RH_INTERIM_DESIGNER', 'VEHICULES_REPARATION_DECIDER'))
   OR (r.code = 'DGA' AND p.code = 'SOCLE_DGA_LIRE');

UPDATE socle.permission p SET autorisation_dg = v.nom
FROM (VALUES ('RH_CONGE_DECIDER',             'Congés'),
             ('RH_INTERIM_DESIGNER',          'Intérim des responsables'),
             ('RH_PRET_DECIDER',              'Prêts internes'),
             ('RH_POSTE_DECIDER',             'Demandes de poste'),
             ('RH_FORMATION_DECIDER',         'Plan de formation'),
             ('VEHICULES_REPARATION_DECIDER', 'Réparations de véhicules')) AS v (code, nom)
WHERE p.code = v.code;

UPDATE socle.permission SET libelle = replace(libelle, '(DG ou DGA)', '(DG, ou DGA autorisé)')
WHERE autorisation_dg IS NOT NULL;

UPDATE socle.role
SET description = 'Décide à la place du DG seulement pour les pouvoirs que le DG lui a donnés (page Pouvoirs du DGA). Portée : toute l''ARCA.'
WHERE code = 'DGA';
