package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProtectionSocialeDepot extends JpaRepository<ProtectionSociale, Long> {

    Optional<ProtectionSociale> findByAgentId(Long agentId);
}
