package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Pret;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PretDepot extends JpaRepository<Pret, Long> {

    List<Pret> findByAgentIdOrderByIdDesc(Long agentId);
}
