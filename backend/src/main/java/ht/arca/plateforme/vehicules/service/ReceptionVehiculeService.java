package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.FichierReceptionDepot;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import ht.arca.plateforme.vehicules.domaine.FichierReception;
import java.io.InputStream;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Papiers de la réception d'un véhicule ; la logistique et le directeur dont elle relève les ajoutent, ceux qui voient le parc les ouvrent. */
@Service
public class ReceptionVehiculeService {

    static final int FICHIERS_MAX = 10;

    private final FichierReceptionDepot depot;
    private final FichiersJoints fichiers;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final JournalAudit audit;

    public ReceptionVehiculeService(FichierReceptionDepot depot, FichiersJoints fichiers, VehiculeService vehicules, ParcService parc,
                                    JournalAudit audit) {
        this.depot = depot;
        this.fichiers = fichiers;
        this.vehicules = vehicules;
        this.parc = parc;
        this.audit = audit;
    }

    public record Fichier(FichierJoint infos, Resource contenu) {
    }

    @Transactional(readOnly = true)
    public List<FichierReception> lister(Long vehiculeId) {
        parc.exigerConsultation();
        return depot.findByVehiculeIdOrderById(vehiculeId);
    }

    /** Ajoute un papier ; le véhicule est verrouillé, donc la limite tient aussi pour deux envois en même temps. */
    @Transactional
    public FichierReception joindre(Long vehiculeId, String nom, String typeMime, InputStream contenu) {
        parc.exigerEnregistrement();
        vehicules.enUsage(vehiculeId);
        if (depot.findByVehiculeIdOrderById(vehiculeId).size() >= FICHIERS_MAX) {
            throw new ErreurMetier("TROP_DE_FICHIERS", FICHIERS_MAX + " fichiers au plus pour la réception.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire(vehiculeId, typeMime, contenu);
        FichierReception f = depot.save(new FichierReception(vehiculeId, FichiersJoints.nettoyer(nom, "reception"), typeMime, e.taille(),
                e.empreinte(), e.chemin()));
        tracer("Papier de réception ajouté : " + f.getNom(), vehiculeId);
        return f;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long vehiculeId, Long id) {
        parc.exigerConsultation();
        FichierReception f = trouver(vehiculeId, id);
        return new Fichier(f, fichiers.lire(f));
    }

    /** Retire un papier et son fichier. */
    @Transactional
    public void retirer(Long vehiculeId, Long id) {
        parc.exigerEnregistrement();
        vehicules.enUsage(vehiculeId);
        FichierReception f = trouver(vehiculeId, id);
        depot.delete(f);
        fichiers.supprimer(List.of(f));
        tracer("Papier de réception retiré : " + f.getNom(), vehiculeId);
    }

    private FichierReception trouver(Long vehiculeId, Long id) {
        return depot.findById(id).filter(f -> f.getVehiculeId().equals(vehiculeId))
                .orElseThrow(() -> ErreurMetier.introuvable("Fichier introuvable."));
    }

    private void tracer(String resume, Long vehiculeId) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, resume).entite("vehicule", vehiculeId).construire());
    }
}
