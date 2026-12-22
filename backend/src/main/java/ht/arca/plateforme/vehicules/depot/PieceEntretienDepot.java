package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PieceEntretienDepot extends JpaRepository<PieceEntretien, Long> {

    List<PieceEntretien> findByEntretienIdOrderById(Long entretienId);

    List<PieceEntretien> findByStatutOrderById(String statut);

    boolean existsByEntretienId(Long entretienId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PieceEntretien p where p.id = ?1")
    Optional<PieceEntretien> verrouiller(Long id);
}
