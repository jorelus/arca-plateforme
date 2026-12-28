package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.FichierReception;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Papiers de la réception des véhicules. */
public interface FichierReceptionDepot extends JpaRepository<FichierReception, Long> {

    List<FichierReception> findByVehiculeIdOrderById(Long vehiculeId);
}
