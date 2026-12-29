package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Interim;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux décisions d'intérim (une au plus par congé). */
public interface InterimDepot extends JpaRepository<Interim, Long> {

    Optional<Interim> findByDemandeCongeId(Long demandeCongeId);

    List<Interim> findByDemandeCongeIdIn(Collection<Long> demandes);
}
