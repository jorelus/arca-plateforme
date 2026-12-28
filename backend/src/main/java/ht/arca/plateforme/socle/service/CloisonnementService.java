package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.OrganigrammeRequetes;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.util.HashSet;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Cloisonnement par direction (D-08, SOC-08, RG-05, annexe A.6), appliqué par le serveur.
 *
 * <p>Chaque module filtre ses requêtes avec {@link #perimetre(String)} et contrôle chaque
 * objet lu ou modifié avec {@link #exigerAcces(String, Long)}. Une permission ne vaut que
 * sur la portée du rôle qui l'apporte : être gestionnaire de stock à la DAF ne donne aucun
 * droit sur le stock d'une autre direction.
 */
@Service
public class CloisonnementService {

    private final OrganigrammeRequetes organigramme;

    public CloisonnementService(OrganigrammeRequetes organigramme) {
        this.organigramme = organigramme;
    }

    /** Périmètre de l'utilisateur connecté pour une permission. */
    public Perimetre perimetre(String permission) {
        return perimetre(utilisateurCourant(), permission);
    }

    /**
     * Entités sur lesquelles l'agent exerce la permission : union de ses rôles qui la portent, avec les sous-entités
     * quand le rôle les inclut. Un rôle sans portée couvre toute l'ARCA.
     */
    public Perimetre perimetre(UtilisateurConnecte u, String permission) {
        if (u == null) {
            return Perimetre.VIDE;
        }
        Set<Long> avecSous = new HashSet<>();
        Set<Long> seules = new HashSet<>();
        for (UtilisateurConnecte.Portee p : u.attributions()) {
            if (!p.permissions().contains(permission)) {
                continue;
            }
            if (p.directionId() == null) {
                return Perimetre.TOUTE_L_ARCA;
            }
            (p.inclutSousDirections() ? avecSous : seules).add(p.directionId());
        }
        Set<Long> directions = new HashSet<>(organigramme.avecDescendantes(avecSous));
        directions.addAll(seules);
        return directions.isEmpty() ? Perimetre.VIDE : new Perimetre(false, Set.copyOf(directions));
    }

    /**
     * Refuse l'accès à un objet appartenant à une direction hors du périmètre. L'objet est dit
     * « introuvable » pour ne pas révéler son existence.
     */
    public void exigerAcces(String permission, Long directionProprietaire) {
        if (!perimetre(permission).couvre(directionProprietaire)) {
            throw ErreurMetier.introuvable("Élément introuvable.");
        }
    }

    public static UtilisateurConnecte utilisateurCourant() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u ? u : null;
    }
}
