package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.api.UtilisateurControleur.AttributionVue;
import ht.arca.plateforme.socle.api.UtilisateurControleur.UtilisateurVue;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Notification;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Espace personnel de l'utilisateur connecté : son profil et ses rôles (SOC-13), ses
 * notifications (SOC-12). Aucune permission particulière n'est exigée : chacun ne voit que
 * ce qui le concerne. Le changement de mot de passe passe par {@code /api/auth/mot-de-passe}.
 */
@RestController
public class ProfilControleur {

    private final UtilisateurDepot utilisateurs;
    private final AttributionRoleDepot attributions;
    private final NotificationService notifications;

    private final ht.arca.plateforme.socle.service.PhotoService photos;

    public ProfilControleur(UtilisateurDepot utilisateurs, AttributionRoleDepot attributions,
                            NotificationService notifications, ht.arca.plateforme.socle.service.PhotoService photos) {
        this.photos = photos;
        this.utilisateurs = utilisateurs;
        this.attributions = attributions;
        this.notifications = notifications;
    }

    /** Fiche de l'agent connecté, ses rôles non retirés et non échus, ses permissions et sa photo. */
    @GetMapping("/api/profil")
    @Transactional(readOnly = true)
    public Profil profil() {
        UtilisateurConnecte moi = moi();
        UtilisateurVue fiche = UtilisateurVue.de(utilisateurs.findById(moi.id())
                .orElseThrow(() -> ErreurMetier.introuvable("Compte introuvable.")));
        List<AttributionVue> roles = attributions.historique(moi.id()).stream()
                .filter(a -> !a.estRetiree())
                .filter(a -> a.getDateFin() == null || !a.getDateFin().isBefore(moi.jourDeCalcul()))
                .map(AttributionVue::de)
                .toList();
        return new Profil(fiche, roles, moi.permissions().stream().sorted().toList(),
                photos.versions(List.of(moi.id())).get(moi.id()));
    }

    @GetMapping("/api/notifications")
    public Notifications mesNotifications() {
        Long id = moi().id();
        return new Notifications(notifications.nonLues(id),
                notifications.dernieres(id).stream().map(NotificationVue::de).toList());
    }

    @PostMapping("/api/notifications/{id}/lue")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerLue(@PathVariable Long id) {
        notifications.marquerLue(moi().id(), id);
    }

    @PostMapping("/api/notifications/lues")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerToutesLues() {
        notifications.marquerToutesLues(moi().id());
    }

    /** L'agent connecté, ou une erreur 401. */
    private static UtilisateurConnecte moi() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u == null) {
            throw new ErreurMetier("NON_CONNECTE", "Connexion requise.", HttpStatus.UNAUTHORIZED);
        }
        return u;
    }

    /** Rôles en cours ou à venir (les rôles échus ou retirés n'y figurent pas). */
    public record Profil(UtilisateurVue utilisateur, List<AttributionVue> roles, List<String> permissions,
                         Long photoVersion) {
    }

    public record Notifications(long nonLues, List<NotificationVue> dernieres) {
    }

    public record NotificationVue(Long id, String module, String type, String titre, String message, String lien,
                                  Instant creeLe, boolean lue) {
        static NotificationVue de(Notification n) {
            return new NotificationVue(n.getId(), n.getModule().name(), n.getType(), n.getTitre(), n.getMessage(),
                    n.getLien(), n.getCreeLe(), n.getLueLe() != null);
        }
    }
}
