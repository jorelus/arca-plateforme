package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.PhotoVehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import ht.arca.plateforme.vehicules.domaine.PhotoVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Photo du véhicule (Orelus, 23 déc. 2026) : la logistique la change, ceux qui voient le parc la voient. */
@Service
public class PhotoVehiculeService {

    private final PhotoVehiculeDepot depot;
    private final FichiersJoints fichiers;
    private final VehiculeService vehicules;
    private final JournalAudit audit;

    public PhotoVehiculeService(PhotoVehiculeDepot depot, FichiersJoints fichiers, VehiculeService vehicules, JournalAudit audit) {
        this.depot = depot;
        this.fichiers = fichiers;
        this.vehicules = vehicules;
        this.audit = audit;
    }

    public record Fichier(FichierJoint infos, Resource contenu) {
    }

    @Transactional(readOnly = true)
    public Optional<PhotoVehicule> photo(Long vehiculeId) {
        vehicules.visible(vehiculeId);
        return depot.findByVehiculeId(vehiculeId);
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long vehiculeId) {
        PhotoVehicule p = photo(vehiculeId).orElseThrow(() -> ErreurMetier.introuvable("Ce véhicule n'a pas de photo."));
        return new Fichier(p, fichiers.lire(p));
    }

    /** Remplace la photo précédente. */
    @Transactional
    public PhotoVehicule changer(Long vehiculeId, String nom, String typeMime, InputStream contenu) {
        Vehicule v = vehicules.modifiable(vehiculeId);
        if ("application/pdf".equals(typeMime)) {
            throw new ErreurMetier("TYPE_REFUSE", "Format accepté : photo JPEG ou PNG.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire(vehiculeId, typeMime, contenu);
        effacer(vehiculeId);
        PhotoVehicule p = depot.save(new PhotoVehicule(vehiculeId, FichiersJoints.nettoyer(nom, "photo"), typeMime, e.taille(),
                e.empreinte(), e.chemin()));
        tracer("Photo du véhicule " + v.getLibelle(), vehiculeId);
        return p;
    }

    @Transactional
    public void retirer(Long vehiculeId) {
        Vehicule v = vehicules.modifiable(vehiculeId);
        effacer(vehiculeId);
        tracer("Photo retirée : " + v.getLibelle(), vehiculeId);
    }

    /** Efface l'ancienne photo, avec son fichier. */
    private void effacer(Long vehiculeId) {
        depot.findByVehiculeId(vehiculeId).ifPresent(p -> {
            depot.delete(p);
            depot.flush();
            fichiers.supprimer(List.of(p));
        });
    }

    private void tracer(String resume, Long vehiculeId) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, resume).entite("vehicule", vehiculeId).construire());
    }
}
