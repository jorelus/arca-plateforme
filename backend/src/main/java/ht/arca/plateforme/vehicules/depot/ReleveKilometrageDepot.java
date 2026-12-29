package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Relevés du compteur des véhicules. */
public interface ReleveKilometrageDepot extends JpaRepository<ReleveKilometrage, Long> {

    List<ReleveKilometrage> findByDateLessThanEqualOrderByVehiculeIdAscDateAscIdAsc(LocalDate au);

    List<ReleveKilometrage> findTop50ByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);

    /** Compteur à l'entrée au parc. */
    Optional<ReleveKilometrage> findFirstByVehiculeIdOrderByDateAscIdAsc(Long vehiculeId);

    Optional<ReleveKilometrage> findFirstByVehiculeIdAndOrigine(Long vehiculeId, OrigineReleve origine);

    Optional<ReleveKilometrage> findFirstByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);
}
