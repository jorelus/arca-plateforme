package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.PeriodeService;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PeriodeServiceDepot extends JpaRepository<PeriodeService, Long> {

    List<PeriodeService> findByAgentIdOrderByDateDebutAscIdAsc(Long agentId);
}
