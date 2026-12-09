package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.DistributionDotation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DistributionDotationDepot extends JpaRepository<DistributionDotation, Long> {

    Optional<DistributionDotation> findByDotationIdAndPeriode(Long dotationId, String periode);
}
