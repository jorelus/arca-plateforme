package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Commune;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommuneDepot extends JpaRepository<Commune, Long> {

    List<Commune> findAllByOrderByDepartementAscArrondissementAscLibelleAsc();
}
