-- Retrait d'un rôle avec effet immédiat, sans suppression (RG-06) : l'attribution reste en base,
-- marquée retirée, pour l'historique. Une attribution retirée ne compte plus dans RG-04.
ALTER TABLE utilisateur_role
    ADD COLUMN retiree_le  timestamptz,
    ADD COLUMN retiree_par bigint REFERENCES utilisateur (id);

ALTER TABLE utilisateur_role DROP CONSTRAINT utilisateur_role_sans_chevauchement;
ALTER TABLE utilisateur_role ADD CONSTRAINT utilisateur_role_sans_chevauchement EXCLUDE USING gist (
    utilisateur_id WITH =,
    role_id WITH =,
    (coalesce(direction_id, 0)) WITH =,
    daterange(date_debut, date_fin, '[]') WITH &&)
    WHERE (retiree_le IS NULL);

-- Recherche des sous-directions (cloisonnement, A.6).
CREATE INDEX direction_actif_idx ON direction (actif);
