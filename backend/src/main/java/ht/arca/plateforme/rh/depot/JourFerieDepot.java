package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.JourFerie;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux jours fériés. */
public interface JourFerieDepot extends JpaRepository<JourFerie, Long> {

    List<JourFerie> findByDateBetweenOrderByDateAsc(LocalDate debut, LocalDate fin);

    boolean existsByDate(LocalDate date);
}
