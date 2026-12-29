package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.PlanFormation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux plans de formation. */
public interface PlanFormationDepot extends JpaRepository<PlanFormation, Long> {

    Optional<PlanFormation> findByExercice(int exercice);
}
