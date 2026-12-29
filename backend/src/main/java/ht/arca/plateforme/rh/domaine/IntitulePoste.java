package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Une façon d'écrire un poste dans les dossiers (« Directeur », « Directrice »). La clé, sans accents, majuscules
 * ni ponctuation, est comparée au poste inscrit au dossier ; elle est unique dans une entité.
 */
@Embeddable
public record IntitulePoste(@Column(name = "direction_id", nullable = false) Long directionId,
                            @Column(nullable = false, length = 150) String intitule,
                            @Column(nullable = false, length = 150) String cle) {

    public static IntitulePoste de(Long directionId, String intitule) {
        return new IntitulePoste(directionId, intitule.trim(), cle(intitule));
    }

    /** Même calcul que dans la migration V6_28. Vide si le texte n'a ni lettre ni chiffre. */
    public static String cle(String texte) {
        return texte == null ? "" : Normalizer.normalize(texte, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
