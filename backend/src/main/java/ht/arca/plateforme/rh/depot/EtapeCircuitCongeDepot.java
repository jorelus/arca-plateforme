package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.EtapeCircuitConge;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux étapes du circuit des congés. */
public interface EtapeCircuitCongeDepot extends JpaRepository<EtapeCircuitConge, Long> {

    List<EtapeCircuitConge> findByActifTrueOrderByOrdreAsc();

    List<EtapeCircuitConge> findAllByOrderByOrdreAsc();
}
