package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.ScanDocumentDepot;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import ht.arca.plateforme.vehicules.domaine.ScanDocument;
import java.io.InputStream;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Papiers scannés du véhicule (Orelus, 23 déc. 2026) : assurance, vitres teintées, vignette, plaque. La logistique
 * ajoute et retire ; ceux qui voient le parc consultent.
 */
@Service
public class ScanDocumentService {

    static final int SCANS_MAX = 10;

    private final ScanDocumentDepot depot;
    private final DocumentVehiculeDepot documents;
    private final FichiersJoints fichiers;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final JournalAudit audit;

    public ScanDocumentService(ScanDocumentDepot depot, DocumentVehiculeDepot documents, FichiersJoints fichiers,
                               VehiculeService vehicules, ParcService parc, JournalAudit audit) {
        this.depot = depot;
        this.documents = documents;
        this.fichiers = fichiers;
        this.vehicules = vehicules;
        this.parc = parc;
        this.audit = audit;
    }

    public record Fichier(FichierJoint infos, Resource contenu) {
    }

    @Transactional(readOnly = true)
    public List<ScanDocument> lister(List<Long> documentIds) {
        parc.exigerConsultation();
        return documentIds.isEmpty() ? List.of() : depot.findByDocumentIdInOrderById(documentIds);
    }

    /** Ajoute un scan au papier, dans la limite du nombre permis. */
    @Transactional
    public ScanDocument joindre(Long documentId, String nom, String typeMime, InputStream contenu) {
        DocumentVehicule d = modifiable(documentId);
        if (depot.countByDocumentId(documentId) >= SCANS_MAX) {
            throw new ErreurMetier("TROP_DE_FICHIERS", SCANS_MAX + " fichiers au plus par papier.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire(d.getVehiculeId(), typeMime, contenu);
        ScanDocument scan = depot.save(new ScanDocument(documentId, FichiersJoints.nettoyer(nom, "papier"), typeMime, e.taille(),
                e.empreinte(), e.chemin()));
        tracer("Scan ajouté : " + scan.getNom(), documentId);
        return scan;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long documentId, Long scanId) {
        parc.exigerConsultation();
        ScanDocument s = trouver(documentId, scanId);
        return new Fichier(s, fichiers.lire(s));
    }

    /** Retire un scan et son fichier. */
    @Transactional
    public void retirer(Long documentId, Long scanId) {
        modifiable(documentId);
        ScanDocument s = trouver(documentId, scanId);
        depot.delete(s);
        fichiers.supprimer(List.of(s));
        tracer("Scan retiré : " + s.getNom(), documentId);
    }

    /** Avant la suppression du papier, dont l'appelant a déjà contrôlé les droits. */
    void retirerTous(Long documentId) {
        List<ScanDocument> scans = depot.findByDocumentIdInOrderById(List.of(documentId));
        depot.deleteAll(scans);
        depot.flush();
        fichiers.supprimer(scans);
    }

    /** Papier, si l'utilisateur gère le parc et si le véhicule n'est pas réformé. */
    private DocumentVehicule modifiable(Long id) {
        parc.exigerGestion();
        DocumentVehicule d = documents.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Document introuvable."));
        vehicules.modifiable(d.getVehiculeId());
        return d;
    }

    private ScanDocument trouver(Long documentId, Long scanId) {
        return depot.findById(scanId).filter(s -> s.getDocumentId().equals(documentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Fichier introuvable."));
    }

    private void tracer(String resume, Long documentId) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, resume)
                .entite("document_vehicule", documentId).construire());
    }
}
