package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Notification;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Accès aux notifications des agents. */
public interface NotificationDepot extends JpaRepository<Notification, Long> {

    /** Notifications d'un agent, de la plus récente à la plus ancienne. */
    @Query("select n from Notification n where n.destinataireId = ?1 order by n.creeLe desc, n.id desc")
    List<Notification> dernieres(Long destinataireId, Pageable page);

    long countByDestinataireIdAndLueLeIsNull(Long destinataireId);

    /** Marque comme lues toutes les notifications d'un agent. */
    @Modifying
    @Query("update Notification n set n.lueLe = ?2 where n.destinataireId = ?1 and n.lueLe is null")
    int marquerToutesLues(Long destinataireId, Instant le);
}
