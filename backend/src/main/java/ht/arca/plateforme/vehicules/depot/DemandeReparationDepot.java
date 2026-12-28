package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.StatutReparation;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Demandes de réparation. */
public interface DemandeReparationDepot extends JpaRepository<DemandeReparation, Long> {

    /** Lit la demande en la verrouillant : deux décisions ne se croisent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DemandeReparation d where d.id = ?1")
    Optional<DemandeReparation> verrouiller(Long id);

    List<DemandeReparation> findAllByOrderByDateDescIdDesc();

    Optional<DemandeReparation> findFirstByVehiculeIdAndStatutIn(Long vehiculeId, Collection<StatutReparation> statuts);

    List<DemandeReparation> findByStatutIn(Collection<StatutReparation> statuts);

    List<DemandeReparation> findByDateBetweenOrderByDateDescIdDesc(LocalDate du, LocalDate au);

    List<DemandeReparation> findByIncidentIdInOrderById(Collection<Long> incidents);

    List<DemandeReparation> findByVehiculeIdAndEntretienIdIsNotNull(Long vehiculeId);

    boolean existsByEntretienId(Long entretienId);
}
