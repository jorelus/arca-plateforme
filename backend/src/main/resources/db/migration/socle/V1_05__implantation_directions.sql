-- Implantation : des directions pourront s'ouvrir dans d'autres départements du pays.
-- Vide = même implantation que l'entité de rattachement (le siège pour la DG).
ALTER TABLE direction
    ADD COLUMN departement varchar(20)
        CHECK (departement IN ('ARTIBONITE', 'CENTRE', 'GRANDE_ANSE', 'NIPPES', 'NORD', 'NORD_EST',
                               'NORD_OUEST', 'OUEST', 'SUD', 'SUD_EST')),
    ADD COLUMN localite varchar(100);
COMMENT ON COLUMN direction.departement IS
    'Département géographique de l''implantation ; vide = celle de l''entité de rattachement.';
COMMENT ON COLUMN direction.localite IS 'Ville ou commune de l''implantation (facultatif).';
