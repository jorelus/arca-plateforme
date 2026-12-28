package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.IntervalleEntretien;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Fréquences des entretiens, pour tout le parc ou propres à un véhicule. */
public interface IntervalleEntretienDepot extends JpaRepository<IntervalleEntretien, Long> {

    /** Valeurs de tout le parc. */
    List<IntervalleEntretien> findByVehiculeIdIsNull();

    List<IntervalleEntretien> findByVehiculeId(Long vehiculeId);
}
