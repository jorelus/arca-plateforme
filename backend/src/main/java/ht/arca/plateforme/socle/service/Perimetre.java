package ht.arca.plateforme.socle.service;

import java.util.Set;

/**
 * Directions dont un utilisateur peut voir les données pour une permission donnée (RG-05, A.6).
 *
 * @param touteLArca vrai si l'une des attributions vaut pour toute l'ARCA
 * @param directions directions couvertes (sous-directions comprises), si {@code touteLArca} est faux
 */
public record Perimetre(boolean touteLArca, Set<Long> directions) {

    public static final Perimetre VIDE = new Perimetre(false, Set.of());
    public static final Perimetre TOUTE_L_ARCA = new Perimetre(true, Set.of());

    public boolean couvre(Long directionId) {
        return touteLArca || (directionId != null && directions.contains(directionId));
    }

    public boolean estVide() {
        return !touteLArca && directions.isEmpty();
    }
}
