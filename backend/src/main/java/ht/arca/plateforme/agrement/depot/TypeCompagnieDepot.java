package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.TypeCompagnie;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux types de compagnie. */
public interface TypeCompagnieDepot extends JpaRepository<TypeCompagnie, Long> {

    /** Recherche par code, sans tenir compte des majuscules. */
    @Query("select t from TypeCompagnie t where upper(t.code) = upper(?1)")
    Optional<TypeCompagnie> trouverParCode(String code);

    List<TypeCompagnie> findAllByOrderByLibelle();
}
