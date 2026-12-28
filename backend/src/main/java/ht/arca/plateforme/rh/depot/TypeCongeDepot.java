package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.TypeConge;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux types de congé. */
public interface TypeCongeDepot extends JpaRepository<TypeConge, Long> {

    Optional<TypeConge> findByCode(String code);

    List<TypeConge> findAllByOrderByLibelleAsc();
}
