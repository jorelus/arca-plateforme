package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Direction;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DirectionDepot extends JpaRepository<Direction, Long> {

    Optional<Direction> findByCode(String code);
}
