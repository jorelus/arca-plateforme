package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.ControleMission;
import ht.arca.plateforme.vehicules.domaine.MomentControle;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Contrôles de l'état des véhicules au départ et au retour des missions. */
public interface ControleMissionDepot extends JpaRepository<ControleMission, Long> {

    List<ControleMission> findByDemandeIdOrderById(Long demandeId);

    /** Les plus récents d'abord ; la fiche du véhicule n'en montre pas davantage. */
    List<ControleMission> findTop20ByVehiculeIdOrderByIdDesc(Long vehiculeId);

    /** Dernier contrôle du véhicule, toutes missions confondues. */
    Optional<ControleMission> findFirstByVehiculeIdOrderByIdDesc(Long vehiculeId);

    Optional<ControleMission> findByDemandeIdAndVehiculeIdAndMoment(Long demandeId, Long vehiculeId, MomentControle moment);

    boolean existsByDemandeIdAndVehiculeIdAndMoment(Long demandeId, Long vehiculeId, MomentControle moment);
}
