package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DotationCarburantDepot extends JpaRepository<DotationCarburant, Long> {

    List<DotationCarburant> findByMois(LocalDate mois);

    boolean existsByMoisAndDirectionId(LocalDate mois, Long directionId);
}
