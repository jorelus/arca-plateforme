-- Dossier du personnel complété (Orelus, 10 et 11 déc. 2026) : statut « consultant », niveau d'étude,
-- photo de l'agent, pièces d'état civil, NINU, état civil, lieu de naissance par commune et compte bancaire.

-- Consultant : travaille sur contrat de prestation, hors du statut de la fonction publique.
ALTER TABLE rh.agent DROP CONSTRAINT agent_statut_emploi_check;
ALTER TABLE rh.agent ADD CONSTRAINT agent_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
ALTER TABLE rh.periode_service DROP CONSTRAINT periode_service_statut_emploi_check;
ALTER TABLE rh.periode_service ADD CONSTRAINT periode_service_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
ALTER TABLE rh.droit_conge DROP CONSTRAINT droit_conge_statut_emploi_check;
ALTER TABLE rh.droit_conge ADD CONSTRAINT droit_conge_statut_emploi_check
    CHECK (statut_emploi IN ('FONCTIONNAIRE', 'CONTRACTUEL', 'STAGIAIRE', 'CONSULTANT', 'AUTRE'));
-- Congé annuel du consultant « selon le contrat de chacun » (Orelus) : 0 jour par défaut, la RH saisit
-- dans le dossier les jours par exercice prévus au contrat.
INSERT INTO rh.droit_conge (type_conge_id, statut_emploi, annees_min, jours)
SELECT id, 'CONSULTANT', 0, 0 FROM rh.type_conge WHERE code = 'ANNUEL';
ALTER TABLE rh.agent ADD COLUMN conge_annuel_contrat integer
    CHECK (conge_annuel_contrat IS NULL OR conge_annuel_contrat BETWEEN 0 AND 60);
COMMENT ON COLUMN rh.agent.conge_annuel_contrat IS
    'Jours ouvrables de congé annuel par exercice prévus au contrat ; ne sert que pour un consultant.';

-- Niveau d'étude le plus élevé atteint, et le diplôme ou domaine correspondant.
ALTER TABLE rh.agent
    ADD COLUMN niveau_etude varchar(20) CHECK (niveau_etude IN ('FONDAMENTAL', 'SECONDAIRE', 'TECHNIQUE',
                                                                 'LICENCE', 'MASTER', 'DOCTORAT')),
    ADD COLUMN diplome varchar(200);
COMMENT ON COLUMN rh.agent.niveau_etude IS 'Niveau d''étude le plus élevé : fondamental, secondaire (bac), technique ou professionnel, licence, master (maîtrise), doctorat.';
COMMENT ON COLUMN rh.agent.diplome IS 'Intitulé du diplôme le plus élevé ou domaine d''études.';

-- Pièces : le dossier garde TOUT ce qui concerne l'agent (Orelus, 11 déc.) : état civil, diplômes, CV,
-- actes de carrière, attestations, lettres et courriers, avis disciplinaires, certificats médicaux.
ALTER TABLE rh.piece_jointe DROP CONSTRAINT piece_jointe_categorie_check;
ALTER TABLE rh.piece_jointe ALTER COLUMN categorie TYPE varchar(30);
ALTER TABLE rh.piece_jointe ADD CONSTRAINT piece_jointe_categorie_check
    CHECK (categorie IN ('IDENTITE', 'ACTE_NAISSANCE', 'DIPLOME', 'CV', 'CONTRAT', 'NOMINATION', 'AFFECTATION',
                         'EVALUATION', 'FORMATION', 'ATTESTATION', 'CORRESPONDANCE', 'DISCIPLINE', 'MEDICAL',
                         'CONGE', 'AUTRE'));
-- Date et référence du document (une lettre n° DRH/2026/045 du 3 mars, par exemple).
ALTER TABLE rh.piece_jointe
    ADD COLUMN date_document date,
    ADD COLUMN reference varchar(100);

-- Photo du dossier : aussi pour les agents sans compte. Une au plus ; l'interface la réduit avant l'envoi.
CREATE TABLE rh.agent_photo (
    agent_id      bigint PRIMARY KEY REFERENCES rh.agent (id),
    contenu       bytea       NOT NULL,
    type_mime     varchar(20) NOT NULL CHECK (type_mime IN ('image/jpeg', 'image/png', 'image/webp')),
    modifiee_le   timestamptz NOT NULL DEFAULT now(),
    modifiee_par  bigint,
    CONSTRAINT agent_photo_taille CHECK (octet_length(contenu) <= 1048576)
);
COMMENT ON TABLE rh.agent_photo IS 'Photo du dossier du personnel, posée par un gestionnaire RH.';

-- NINU (numéro d'identification nationale unique, sur la carte d'identification nationale) : c'est le
-- terme officiel, pas « NIN » (Orelus, 11 déc.).
ALTER TABLE rh.agent RENAME COLUMN nin TO ninu;
COMMENT ON COLUMN rh.agent.ninu IS 'Numéro d''identification nationale unique (carte d''identification nationale).';

-- État civil (situation matrimoniale).
ALTER TABLE rh.agent ADD COLUMN etat_civil varchar(20)
    CHECK (etat_civil IN ('CELIBATAIRE', 'MARIE', 'PLACE', 'DIVORCE', 'VEUF'));
COMMENT ON COLUMN rh.agent.etat_civil IS 'Célibataire, marié(e), placé(e) (union libre), divorcé(e), veuf ou veuve.';

-- Lieu de naissance : département › arrondissement › commune d'Haïti. Liste de référence établie
-- d'après la division territoriale publiée (IHSI) ; une commune nouvelle s'ajoute par une migration.
CREATE TABLE rh.commune (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    departement     varchar(20) NOT NULL CHECK (departement IN ('ARTIBONITE', 'CENTRE', 'GRANDE_ANSE', 'NIPPES',
                                                                'NORD', 'NORD_EST', 'NORD_OUEST', 'OUEST', 'SUD',
                                                                'SUD_EST')),
    arrondissement  varchar(60) NOT NULL,
    libelle         varchar(60) NOT NULL,
    UNIQUE (departement, arrondissement, libelle)
);
COMMENT ON TABLE rh.commune IS 'Communes d''Haïti avec leur arrondissement et leur département (lieu de naissance).';
-- 10 départements, 42 arrondissements, 148 communes
INSERT INTO rh.commune (departement, arrondissement, libelle) VALUES
    ('ARTIBONITE', 'Dessalines', 'Dessalines'),
    ('ARTIBONITE', 'Dessalines', 'Desdunes'),
    ('ARTIBONITE', 'Dessalines', 'Grande-Saline'),
    ('ARTIBONITE', 'Dessalines', 'Petite-Rivière-de-l''Artibonite'),
    ('ARTIBONITE', 'Gonaïves', 'Gonaïves'),
    ('ARTIBONITE', 'Gonaïves', 'Ennery'),
    ('ARTIBONITE', 'Gonaïves', 'L''Estère'),
    ('ARTIBONITE', 'Gros-Morne', 'Gros-Morne'),
    ('ARTIBONITE', 'Gros-Morne', 'Anse-Rouge'),
    ('ARTIBONITE', 'Gros-Morne', 'Terre-Neuve'),
    ('ARTIBONITE', 'Marmelade', 'Marmelade'),
    ('ARTIBONITE', 'Marmelade', 'Saint-Michel-de-l''Attalaye'),
    ('ARTIBONITE', 'Saint-Marc', 'Saint-Marc'),
    ('ARTIBONITE', 'Saint-Marc', 'Les Arcadins'),
    ('ARTIBONITE', 'Saint-Marc', 'La Chapelle'),
    ('ARTIBONITE', 'Saint-Marc', 'Liancourt'),
    ('ARTIBONITE', 'Saint-Marc', 'Verrettes'),
    ('ARTIBONITE', 'Saint-Marc', 'Montrouis'),
    ('CENTRE', 'Cerca-la-Source', 'Cerca-la-Source'),
    ('CENTRE', 'Cerca-la-Source', 'Thomassique'),
    ('CENTRE', 'Hinche', 'Hinche'),
    ('CENTRE', 'Hinche', 'Cerca-Carvajal'),
    ('CENTRE', 'Hinche', 'Maïssade'),
    ('CENTRE', 'Hinche', 'Thomonde'),
    ('CENTRE', 'Lascahobas', 'Lascahobas'),
    ('CENTRE', 'Lascahobas', 'Baptiste'),
    ('CENTRE', 'Lascahobas', 'Belladère'),
    ('CENTRE', 'Lascahobas', 'Savanette'),
    ('CENTRE', 'Mirebalais', 'Mirebalais'),
    ('CENTRE', 'Mirebalais', 'Boucan-Carré'),
    ('CENTRE', 'Mirebalais', 'Saut-d''Eau'),
    ('GRANDE_ANSE', 'Anse-d''Hainault', 'Anse-d''Hainault'),
    ('GRANDE_ANSE', 'Anse-d''Hainault', 'Dame-Marie'),
    ('GRANDE_ANSE', 'Anse-d''Hainault', 'Les Irois'),
    ('GRANDE_ANSE', 'Corail', 'Corail'),
    ('GRANDE_ANSE', 'Corail', 'Beaumont'),
    ('GRANDE_ANSE', 'Corail', 'Pestel'),
    ('GRANDE_ANSE', 'Corail', 'Roseaux'),
    ('GRANDE_ANSE', 'Jérémie', 'Jérémie'),
    ('GRANDE_ANSE', 'Jérémie', 'Abricots'),
    ('GRANDE_ANSE', 'Jérémie', 'Bonbon'),
    ('GRANDE_ANSE', 'Jérémie', 'Chambellan'),
    ('GRANDE_ANSE', 'Jérémie', 'Marfranc'),
    ('GRANDE_ANSE', 'Jérémie', 'Moron'),
    ('NIPPES', 'Anse-à-Veau', 'Anse-à-Veau'),
    ('NIPPES', 'Anse-à-Veau', 'Arnaud'),
    ('NIPPES', 'Anse-à-Veau', 'L''Asile'),
    ('NIPPES', 'Anse-à-Veau', 'Petit-Trou-de-Nippes'),
    ('NIPPES', 'Anse-à-Veau', 'Plaisance-du-Sud'),
    ('NIPPES', 'Baradères', 'Baradères'),
    ('NIPPES', 'Baradères', 'Grand-Boucan'),
    ('NIPPES', 'Miragoâne', 'Miragoâne'),
    ('NIPPES', 'Miragoâne', 'Fonds-des-Nègres'),
    ('NIPPES', 'Miragoâne', 'Paillant'),
    ('NIPPES', 'Miragoâne', 'Petite-Rivière-de-Nippes'),
    ('NORD', 'Acul-du-Nord', 'Acul-du-Nord'),
    ('NORD', 'Acul-du-Nord', 'Milot'),
    ('NORD', 'Acul-du-Nord', 'Plaine-du-Nord'),
    ('NORD', 'Borgne', 'Borgne'),
    ('NORD', 'Borgne', 'Port-Margot'),
    ('NORD', 'Cap-Haïtien', 'Cap-Haïtien'),
    ('NORD', 'Cap-Haïtien', 'Limonade'),
    ('NORD', 'Cap-Haïtien', 'Quartier-Morin'),
    ('NORD', 'Grande-Rivière-du-Nord', 'Grande-Rivière-du-Nord'),
    ('NORD', 'Grande-Rivière-du-Nord', 'Bahon'),
    ('NORD', 'Limbé', 'Limbé'),
    ('NORD', 'Limbé', 'Bas-Limbé'),
    ('NORD', 'Plaisance', 'Plaisance'),
    ('NORD', 'Plaisance', 'Pilate'),
    ('NORD', 'Saint-Raphaël', 'Saint-Raphaël'),
    ('NORD', 'Saint-Raphaël', 'Dondon'),
    ('NORD', 'Saint-Raphaël', 'La Victoire'),
    ('NORD', 'Saint-Raphaël', 'Pignon'),
    ('NORD', 'Saint-Raphaël', 'Ranquitte'),
    ('NORD_EST', 'Fort-Liberté', 'Fort-Liberté'),
    ('NORD_EST', 'Fort-Liberté', 'Ferrier'),
    ('NORD_EST', 'Fort-Liberté', 'Perches'),
    ('NORD_EST', 'Ouanaminthe', 'Ouanaminthe'),
    ('NORD_EST', 'Ouanaminthe', 'Capotille'),
    ('NORD_EST', 'Ouanaminthe', 'Mont-Organisé'),
    ('NORD_EST', 'Trou-du-Nord', 'Trou-du-Nord'),
    ('NORD_EST', 'Trou-du-Nord', 'Caracol'),
    ('NORD_EST', 'Trou-du-Nord', 'Sainte-Suzanne'),
    ('NORD_EST', 'Trou-du-Nord', 'Terrier-Rouge'),
    ('NORD_EST', 'Trou-du-Nord', 'Grand-Bassin'),
    ('NORD_EST', 'Vallières', 'Vallières'),
    ('NORD_EST', 'Vallières', 'Carice'),
    ('NORD_EST', 'Vallières', 'Mombin-Crochu'),
    ('NORD_OUEST', 'Môle-Saint-Nicolas', 'Môle-Saint-Nicolas'),
    ('NORD_OUEST', 'Môle-Saint-Nicolas', 'Baie-de-Henne'),
    ('NORD_OUEST', 'Môle-Saint-Nicolas', 'Bombardopolis'),
    ('NORD_OUEST', 'Môle-Saint-Nicolas', 'Jean-Rabel'),
    ('NORD_OUEST', 'Port-de-Paix', 'Port-de-Paix'),
    ('NORD_OUEST', 'Port-de-Paix', 'Bassin-Bleu'),
    ('NORD_OUEST', 'Port-de-Paix', 'Chansolme'),
    ('NORD_OUEST', 'Port-de-Paix', 'La Tortue'),
    ('NORD_OUEST', 'Port-de-Paix', 'Lapointe'),
    ('NORD_OUEST', 'Saint-Louis-du-Nord', 'Saint-Louis-du-Nord'),
    ('NORD_OUEST', 'Saint-Louis-du-Nord', 'Anse-à-Foleur'),
    ('OUEST', 'Arcahaie', 'Arcahaie'),
    ('OUEST', 'Arcahaie', 'Cabaret'),
    ('OUEST', 'Croix-des-Bouquets', 'Croix-des-Bouquets'),
    ('OUEST', 'Croix-des-Bouquets', 'Cornillon'),
    ('OUEST', 'Croix-des-Bouquets', 'Fonds-Verrettes'),
    ('OUEST', 'Croix-des-Bouquets', 'Ganthier'),
    ('OUEST', 'Croix-des-Bouquets', 'Thomazeau'),
    ('OUEST', 'La Gonâve', 'Anse-à-Galets'),
    ('OUEST', 'La Gonâve', 'Pointe-à-Raquette'),
    ('OUEST', 'Léogâne', 'Léogâne'),
    ('OUEST', 'Léogâne', 'Grand-Goâve'),
    ('OUEST', 'Léogâne', 'Petit-Goâve'),
    ('OUEST', 'Port-au-Prince', 'Port-au-Prince'),
    ('OUEST', 'Port-au-Prince', 'Carrefour'),
    ('OUEST', 'Port-au-Prince', 'Cité Soleil'),
    ('OUEST', 'Port-au-Prince', 'Delmas'),
    ('OUEST', 'Port-au-Prince', 'Gressier'),
    ('OUEST', 'Port-au-Prince', 'Kenscoff'),
    ('OUEST', 'Port-au-Prince', 'Pétion-Ville'),
    ('OUEST', 'Port-au-Prince', 'Tabarre'),
    ('SUD', 'Aquin', 'Aquin'),
    ('SUD', 'Aquin', 'Cavaillon'),
    ('SUD', 'Aquin', 'Fond-des-Blancs'),
    ('SUD', 'Aquin', 'Saint-Louis-du-Sud'),
    ('SUD', 'Chardonnières', 'Chardonnières'),
    ('SUD', 'Chardonnières', 'Les Anglais'),
    ('SUD', 'Chardonnières', 'Tiburon'),
    ('SUD', 'Côteaux', 'Côteaux'),
    ('SUD', 'Côteaux', 'Port-à-Piment'),
    ('SUD', 'Côteaux', 'Roche-à-Bateau'),
    ('SUD', 'Les Cayes', 'Les Cayes'),
    ('SUD', 'Les Cayes', 'Camp-Perrin'),
    ('SUD', 'Les Cayes', 'Chantal'),
    ('SUD', 'Les Cayes', 'Île-à-Vache'),
    ('SUD', 'Les Cayes', 'Maniche'),
    ('SUD', 'Les Cayes', 'Torbeck'),
    ('SUD', 'Port-Salut', 'Port-Salut'),
    ('SUD', 'Port-Salut', 'Arniquet'),
    ('SUD', 'Port-Salut', 'Saint-Jean-du-Sud'),
    ('SUD_EST', 'Bainet', 'Bainet'),
    ('SUD_EST', 'Bainet', 'Côtes-de-Fer'),
    ('SUD_EST', 'Belle-Anse', 'Belle-Anse'),
    ('SUD_EST', 'Belle-Anse', 'Anse-à-Pitres'),
    ('SUD_EST', 'Belle-Anse', 'Grand-Gosier'),
    ('SUD_EST', 'Belle-Anse', 'Thiotte'),
    ('SUD_EST', 'Jacmel', 'Jacmel'),
    ('SUD_EST', 'Jacmel', 'Cayes-Jacmel'),
    ('SUD_EST', 'Jacmel', 'La Vallée-de-Jacmel'),
    ('SUD_EST', 'Jacmel', 'Marigot');

-- La commune pour une naissance en Haïti ; le texte libre lieu_naissance garde une naissance à
-- l'étranger (ville et pays) et les saisies faites avant la liste.
ALTER TABLE rh.agent ADD COLUMN commune_naissance_id bigint REFERENCES rh.commune (id);

-- Compte bancaire (virement du salaire) : la banque est prise dans la liste des banques agréées par la
-- BRH ; une nouvelle banque s'ajoute par une migration.
CREATE TABLE rh.banque (
    code     varchar(20)  PRIMARY KEY,
    libelle  varchar(150) NOT NULL,
    actif    boolean      NOT NULL DEFAULT true
);
COMMENT ON TABLE rh.banque IS 'Banques agréées par la Banque de la République d''Haïti (liste BRH, 2026).';
INSERT INTO rh.banque (code, libelle) VALUES
    ('BNC', 'Banque Nationale de Crédit (BNC)'),
    ('BNDA', 'Banque Nationale de Développement Agricole (BNDA)'),
    ('BPH', 'Banque Populaire Haïtienne (BPH)'),
    ('BUH', 'Banque de l''Union Haïtienne (BUH)'),
    ('CAPITAL', 'Capital Bank'),
    ('CITIBANK', 'Citibank N.A. (succursale d''Haïti)'),
    ('SOGEBANK', 'Sogebank'),
    ('SOGEBEL', 'Sogebel'),
    ('UNIBANK', 'Unibank');
ALTER TABLE rh.agent
    ADD COLUMN banque_code varchar(20) REFERENCES rh.banque (code),
    ADD COLUMN numero_compte varchar(34),
    ADD CONSTRAINT agent_compte_avec_banque CHECK (numero_compte IS NULL OR banque_code IS NOT NULL);
COMMENT ON COLUMN rh.agent.numero_compte IS 'Numéro du compte bancaire de l''agent (virement du salaire).';
