package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Lieu;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux lieux. */
public interface LieuDepot extends JpaRepository<Lieu, Long> {

    List<Lieu> findAllByOrderByLibelle();

    Optional<Lieu> findByLibelleIgnoreCase(String libelle);
}
