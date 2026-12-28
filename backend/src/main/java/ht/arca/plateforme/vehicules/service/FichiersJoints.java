package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Photos et PDF du parc sur le volume des pièces ; à appeler dans une transaction, que le fichier suit. */
@Component
class FichiersJoints {

    private static final Set<String> TYPES_ACCEPTES = Set.of("image/jpeg", "image/png", "application/pdf");

    private final StockageFichiers stockage;

    FichiersJoints(StockageFichiers stockage) {
        this.stockage = stockage;
    }

    /** Contrôle le format et enregistre le fichier ; il est effacé si l'opération échoue ensuite. */
    StockageFichiers.Ecrit ecrire(Long vehiculeId, String typeMime, InputStream contenu) {
        return ecrire("vehicules/" + vehiculeId, typeMime, contenu);
    }

    /** Le fichier est écrit tout de suite ; il est effacé si l'enregistrement échoue ensuite. */
    StockageFichiers.Ecrit ecrire(String dossier, String typeMime, InputStream contenu) {
        if (typeMime == null || !TYPES_ACCEPTES.contains(typeMime)) {
            throw new ErreurMetier("TYPE_REFUSE", "Format accepté : photo JPEG ou PNG, ou PDF.");
        }
        StockageFichiers.Ecrit e = stockage.ecrire(dossier, contenu);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int statut) {
                if (statut != STATUS_COMMITTED) {
                    stockage.supprimer(e.chemin());
                }
            }
        });
        if (e.taille() == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        return e;
    }

    Resource lire(FichierJoint f) {
        return stockage.lire(f.getChemin());
    }

    /** Un fichier ne s'efface qu'une fois la suppression validée en base. */
    void supprimer(List<? extends FichierJoint> fichiers) {
        List<String> chemins = fichiers.stream().map(FichierJoint::getChemin).toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                chemins.forEach(stockage::supprimer);
            }
        });
    }

    static String nettoyer(String nom, String defaut) {
        String n = nom == null ? "" : nom.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}\"]", "").trim();
        return n.isEmpty() ? defaut : n.length() > 255 ? n.substring(n.length() - 255) : n;
    }
}
