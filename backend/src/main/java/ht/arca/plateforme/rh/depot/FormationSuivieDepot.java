package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.FormationSuivie;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux formations suivies par les agents. */
public interface FormationSuivieDepot extends JpaRepository<FormationSuivie, Long> {

    List<FormationSuivie> findByAgentIdOrderByDateDebutDescIdDesc(Long agentId);
}
