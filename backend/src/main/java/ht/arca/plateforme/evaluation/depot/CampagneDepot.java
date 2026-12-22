package ht.arca.plateforme.evaluation.depot;

import ht.arca.plateforme.evaluation.domaine.Campagne;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampagneDepot extends JpaRepository<Campagne, Long> {

    List<Campagne> findAllByOrderByExerciceDescIdDesc();

    boolean existsByQuestionnaireId(Long questionnaireId);
}
