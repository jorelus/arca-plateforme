package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.PostePrevu;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux postes prévus. */
public interface PostePrevuDepot extends JpaRepository<PostePrevu, Long> {

    List<PostePrevu> findByDirectionId(Long directionId);
}
