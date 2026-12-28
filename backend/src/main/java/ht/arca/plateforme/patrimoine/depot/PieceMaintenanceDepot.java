package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.PieceMaintenance;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux pièces demandées au magasin pour une maintenance. */
public interface PieceMaintenanceDepot extends JpaRepository<PieceMaintenance, Long> {

    List<PieceMaintenance> findByMaintenanceIdOrderById(Long maintenanceId);

    List<PieceMaintenance> findByStatutOrderById(String statut);

    /** Lit la demande de pièce en la verrouillant : elle ne peut pas être servie deux fois. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PieceMaintenance p where p.id = ?1")
    Optional<PieceMaintenance> verrouiller(Long id);
}
