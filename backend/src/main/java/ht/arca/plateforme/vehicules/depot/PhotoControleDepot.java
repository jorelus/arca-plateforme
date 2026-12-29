package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PhotoControle;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Photos des contrôles au départ et au retour. */
public interface PhotoControleDepot extends JpaRepository<PhotoControle, Long> {

    List<PhotoControle> findByControleIdInOrderById(Collection<Long> controles);

    long countByControleId(Long controleId);
}
