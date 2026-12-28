package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.DecisionAgrement;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux décisions d'agrément. */
public interface DecisionAgrementDepot extends JpaRepository<DecisionAgrement, Long> {

    List<DecisionAgrement> findByCompagnieIdOrderByDateDecisionDescIdDesc(Long compagnieId);
}
