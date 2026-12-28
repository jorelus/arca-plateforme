package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.FichierFacture;
import ht.arca.plateforme.socle.service.DroitsService;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Factures des modules Stock et Patrimoine sur le volume des pièces. {@code ecrire} s'appelle dans une
 * transaction : si elle échoue, le fichier est effacé.
 */
@Component
public class StockageFactures {

    /** Nombre de fichiers gardés pour un même achat ou une même réparation. */
    public static final int FACTURES_MAX = 10;

    private static final Set<String> TYPES_ACCEPTES = Set.of("image/jpeg", "image/png", "application/pdf");

    private final StockageFichiers stockage;
    private final DroitsService droits;
    private final ZoneId fuseau;

    public StockageFactures(StockageFichiers stockage, DroitsService droits, @Value("${arca.fuseau-affichage}") String fuseau) {
        this.stockage = stockage;
        this.droits = droits;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Vrai le jour de l'ajout, à l'heure d'Haïti : même règle que pour les factures des véhicules. */
    public boolean retirable(FichierFacture f) {
        return f.getCreeLe().atZone(fuseau).toLocalDate().equals(droits.aujourdhui());
    }

    /** Marque comme retirée une facture jointe par erreur le jour même ; la ligne et le fichier sont gardés. */
    public void retirer(FichierFacture f) {
        if (!retirable(f)) {
            throw new ErreurMetier("FACTURE_CONSERVEE", "Une facture ne se retire que le jour où elle est ajoutée. Vous pouvez en ajouter une autre.");
        }
        f.retirer(Instant.now());
    }

    /** Contrôle le nombre et le format, puis enregistre le fichier ; il est effacé si l'opération échoue ensuite. */
    public StockageFichiers.Ecrit ecrire(String dossier, long dejaJointes, String typeMime, InputStream contenu) {
        if (dejaJointes >= FACTURES_MAX) {
            throw new ErreurMetier("TROP_DE_FICHIERS", FACTURES_MAX + " fichiers au plus par achat ou réparation.");
        }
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
        // Vérifié après l'écriture : c'est elle qui donne la taille réelle.
        if (e.taille() == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        return e;
    }

    public Resource lire(String chemin) {
        return stockage.lire(chemin);
    }

    /** Nom d'origine, sans séparateur de dossier ni caractère de contrôle. */
    public static String nettoyer(String nom) {
        String n = nom == null ? "" : nom.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}\"]", "").trim();
        return n.isEmpty() ? "facture" : n.length() > 255 ? n.substring(n.length() - 255) : n;
    }
}
