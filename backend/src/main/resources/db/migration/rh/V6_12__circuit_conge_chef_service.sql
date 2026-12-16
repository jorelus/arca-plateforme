-- Circuit des congés (Orelus, 15 déc. 2026) : la demande d'un agent recueille l'avis de son chef
-- de service, puis de son directeur, passe au contrôle de la DRH et à la décision de la DG.
-- L'étape du directeur général adjoint est désactivée (elle reste paramétrable : Paramètres des
-- congés › Circuit). Les demandes déjà en attente du DGA gardent leur étape jusqu'à son avis.
UPDATE rh.etape_circuit_conge
   SET libelle = 'Avis du chef de service (supérieur hiérarchique immédiat)'
 WHERE code = 'AVIS_SUPERIEUR';

UPDATE rh.etape_circuit_conge SET actif = false WHERE code = 'AVIS_DGA';
