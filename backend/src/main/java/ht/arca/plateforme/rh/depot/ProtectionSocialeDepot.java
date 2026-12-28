package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux fiches assurance et retraite (une par agent). */
public interface ProtectionSocialeDepot extends JpaRepository<ProtectionSociale, Long> {

    Optional<ProtectionSociale> findByAgentId(Long agentId);
}
