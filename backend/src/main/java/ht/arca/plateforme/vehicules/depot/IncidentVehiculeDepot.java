package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.IncidentVehicule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accidents et pannes ; un dossier sans date de clôture est ouvert. */
public interface IncidentVehiculeDepot extends JpaRepository<IncidentVehicule, Long> {

    List<IncidentVehicule> findByVehiculeIdAndClosLeIsNullOrderByDateAscIdAsc(Long vehiculeId);

    List<IncidentVehicule> findByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);

    List<IncidentVehicule> findAllByOrderByDateDescIdDesc();

    List<IncidentVehicule> findByCreeParOrderByDateDescIdDesc(Long creePar);
}
