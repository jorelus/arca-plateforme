package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Papiers des véhicules (assurance, vignette, inspection…). */
public interface DocumentVehiculeDepot extends JpaRepository<DocumentVehicule, Long> {

    List<DocumentVehicule> findByVehiculeIdOrderByDateEcheanceDescIdDesc(Long vehiculeId);
}
