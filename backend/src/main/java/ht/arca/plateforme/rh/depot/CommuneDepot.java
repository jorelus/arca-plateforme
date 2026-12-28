package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Commune;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux communes d'Haïti, avec leur arrondissement et leur département. */
public interface CommuneDepot extends JpaRepository<Commune, Long> {

    List<Commune> findAllByOrderByDepartementAscArrondissementAscLibelleAsc();
}
