package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PermisChauffeur;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Permis de conduire, un par agent. */
public interface PermisChauffeurDepot extends JpaRepository<PermisChauffeur, Long> {

    List<PermisChauffeur> findAllByOrderByDateExpirationAscIdAsc();

    Optional<PermisChauffeur> findByAgentId(Long agentId);
}
