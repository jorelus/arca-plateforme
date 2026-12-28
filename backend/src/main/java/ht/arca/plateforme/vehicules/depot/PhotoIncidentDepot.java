package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PhotoIncident;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Photos des accidents et des pannes. */
public interface PhotoIncidentDepot extends JpaRepository<PhotoIncident, Long> {

    List<PhotoIncident> findByIncidentIdInOrderById(Collection<Long> incidents);

    long countByIncidentId(Long incidentId);
}
