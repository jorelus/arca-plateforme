package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux événements de carrière des agents. */
public interface EvenementCarriereDepot extends JpaRepository<EvenementCarriere, Long> {

    List<EvenementCarriere> findByAgentIdOrderByDateEffetAscIdAsc(Long agentId);

    List<EvenementCarriere> findByAgentIdIn(Collection<Long> agentIds);
}
