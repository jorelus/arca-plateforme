package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.FichierReparation;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FichierReparationDepot extends JpaRepository<FichierReparation, Long> {

    List<FichierReparation> findByDemandeIdInOrderById(Collection<Long> demandes);

    long countByDemandeId(Long demandeId);
}
