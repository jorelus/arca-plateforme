package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.NotificationDepot;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Notification;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notifications dans l'application (D-17, SOC-12). Les modules appellent {@link #notifier} dans
 * la transaction de l'action (demande à valider, seuil de stock atteint, échéance…) ; la
 * notification n'existe donc que si l'action a abouti. L'envoi par courriel viendra plus tard.
 */
@Service
public class NotificationService {

    private static final int NOMBRE_AFFICHE = 50;

    private final NotificationDepot notifications;
    private final Clock horloge;

    public NotificationService(NotificationDepot notifications, Clock horloge) {
        this.notifications = notifications;
        this.horloge = horloge;
    }

    /**
     * @param lien adresse dans l'interface (ex. {@code /stock/demandes/42}), facultative
     */
    @Transactional
    public Notification notifier(Long destinataireId, Module module, String type, String titre, String message,
                                 String lien) {
        return notifications.save(new Notification(destinataireId, module, type, tronquer(titre, 150),
                tronquer(message, 500), lien, horloge.instant()));
    }

    @Transactional
    public void notifierTous(Collection<Long> destinataires, Module module, String type, String titre, String message,
                             String lien) {
        destinataires.stream().distinct().forEach(d -> notifier(d, module, type, titre, message, lien));
    }

    @Transactional(readOnly = true)
    public List<Notification> dernieres(Long utilisateurId) {
        return notifications.dernieres(utilisateurId, PageRequest.of(0, NOMBRE_AFFICHE));
    }

    @Transactional(readOnly = true)
    public long nonLues(Long utilisateurId) {
        return notifications.countByDestinataireIdAndLueLeIsNull(utilisateurId);
    }

    /** Marque une notification comme lue ; celle d'un autre agent est traitée comme introuvable. */
    @Transactional
    public void marquerLue(Long utilisateurId, Long notificationId) {
        Notification n = notifications.findById(notificationId)
                .filter(x -> x.getDestinataireId().equals(utilisateurId))
                .orElseThrow(() -> ErreurMetier.introuvable("Notification introuvable."));
        n.marquerLue(horloge.instant());
    }

    @Transactional
    public int marquerToutesLues(Long utilisateurId) {
        return notifications.marquerToutesLues(utilisateurId, horloge.instant());
    }

    private static String tronquer(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
