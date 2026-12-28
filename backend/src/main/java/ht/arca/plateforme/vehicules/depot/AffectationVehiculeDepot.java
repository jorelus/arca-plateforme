package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Affectations des véhicules ; celle qui n'a pas de date de fin est en cours. */
public interface AffectationVehiculeDepot extends JpaRepository<AffectationVehicule, Long> {

    Optional<AffectationVehicule> findByVehiculeIdAndDateFinIsNull(Long vehiculeId);

    List<AffectationVehicule> findByDateFinIsNull();

    List<AffectationVehicule> findByVehiculeIdOrderByDateDebutDescIdDesc(Long vehiculeId);

    List<AffectationVehicule> findByAgentIdAndDateFinIsNull(Long agentId);
}
