package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.PhotoVehicule;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Photo du véhicule, une seule par véhicule. */
public interface PhotoVehiculeDepot extends JpaRepository<PhotoVehicule, Long> {

    Optional<PhotoVehicule> findByVehiculeId(Long vehiculeId);
}
