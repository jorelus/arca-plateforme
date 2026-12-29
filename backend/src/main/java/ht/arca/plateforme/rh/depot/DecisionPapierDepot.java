package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.DecisionPapier;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux décisions signées sur papier par l'intérimaire extérieur du DG. */
public interface DecisionPapierDepot extends JpaRepository<DecisionPapier, Long> {

    Optional<DecisionPapier> findFirstByObjetAndObjetIdOrderByIdDesc(DecisionPapier.Objet objet, Long objetId);
}
