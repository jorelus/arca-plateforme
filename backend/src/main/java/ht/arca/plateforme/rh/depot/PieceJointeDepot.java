package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.PieceJointe;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux pièces des dossiers ; une pièce retirée reste en base. */
public interface PieceJointeDepot extends JpaRepository<PieceJointe, Long> {

    List<PieceJointe> findByAgentIdAndRetireeFalseOrderByCreeLeDescIdDesc(Long agentId);
}
