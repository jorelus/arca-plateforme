package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Logiciel;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès au catalogue des logiciels. */
public interface LogicielDepot extends JpaRepository<Logiciel, Long> {

    List<Logiciel> findAllByOrderByNom();

    Optional<Logiciel> findByNomIgnoreCase(String nom);
}
