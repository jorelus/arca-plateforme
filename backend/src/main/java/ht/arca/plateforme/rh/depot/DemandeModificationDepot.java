package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.DemandeModification;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux demandes de modification des dossiers. */
public interface DemandeModificationDepot extends JpaRepository<DemandeModification, Long> {

    List<DemandeModification> findByStatutOrderByDemandeeLeAscIdAsc(DemandeModification.Statut statut);

    List<DemandeModification> findByAgentIdOrderByDemandeeLeDescIdDesc(Long agentId);
}
