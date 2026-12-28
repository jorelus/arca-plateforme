package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.SoldeConge;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux soldes de congé saisis, par agent, type et exercice. */
public interface SoldeCongeDepot extends JpaRepository<SoldeConge, Long> {

    Optional<SoldeConge> findByAgentIdAndTypeCongeIdAndExercice(Long agentId, Long typeCongeId, int exercice);
}
