package ht.arca.plateforme.socle.securite;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * L'utilisateur authentifié, gardé en session. Ses droits sont recalculés régulièrement
 * (voir {@link RafraichissementDroitsFiltre}) pour qu'un rôle échu ou un compte suspendu
 * cesse d'agir sans attendre la déconnexion (D-13).
 *
 * @param attributions les rôles actifs du jour, avec leur portée (utilisée par le cloisonnement)
 * @param permissions  l'union des permissions des rôles actifs
 */
public record UtilisateurConnecte(
        Long id,
        String identifiant,
        String nomComplet,
        Long directionId,
        List<Portee> attributions,
        Set<String> permissions,
        boolean exige2fa,
        Instant chargeLe,
        LocalDate jourDeCalcul) implements Serializable {

    /**
     * Portée d'une attribution : directionId vide = toute l'ARCA.
     *
     * @param permissions permissions apportées par ce rôle, sur cette portée seulement
     */
    public record Portee(String roleCode, Long directionId, boolean inclutSousDirections, Set<String> permissions)
            implements Serializable {
    }

    public boolean aPermission(String code) {
        return permissions.contains(code);
    }
}
