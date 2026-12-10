package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Categorie;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategorieDepot extends JpaRepository<Categorie, Long> {

    List<Categorie> findAllByOrderByLibelle();

    Optional<Categorie> findByCode(String code);
}
