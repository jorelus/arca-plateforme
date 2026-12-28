package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Proche;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux proches des agents. */
public interface ProcheDepot extends JpaRepository<Proche, Long> {

    List<Proche> findByAgentIdOrderByIdAsc(Long agentId);
}
