package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Pièces demandées au Stock pour les entretiens. */
public interface PieceEntretienDepot extends JpaRepository<PieceEntretien, Long> {

    List<PieceEntretien> findByEntretienIdOrderById(Long entretienId);

    List<PieceEntretien> findByStatutOrderById(String statut);

    /** Pièces servies par le Stock pendant la période, début compris, fin exclue. */
    List<PieceEntretien> findByStatutAndTraiteeLeGreaterThanEqualAndTraiteeLeLessThan(String statut, Instant du, Instant au);

    boolean existsByEntretienId(Long entretienId);

    /** Lit la pièce en la verrouillant : elle ne se sert pas deux fois. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PieceEntretien p where p.id = ?1")
    Optional<PieceEntretien> verrouiller(Long id);
}
