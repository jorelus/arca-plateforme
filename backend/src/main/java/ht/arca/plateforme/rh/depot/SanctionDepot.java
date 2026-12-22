package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Sanction;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SanctionDepot extends JpaRepository<Sanction, Long> {

    List<Sanction> findByAgentIdOrderByDateDecisionDescIdDesc(Long agentId);
}
