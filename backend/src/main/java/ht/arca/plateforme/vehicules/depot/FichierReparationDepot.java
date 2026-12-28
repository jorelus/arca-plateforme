package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.CategorieFichierReparation;
import ht.arca.plateforme.vehicules.domaine.FichierReparation;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FichierReparationDepot extends JpaRepository<FichierReparation, Long> {

    List<FichierReparation> findByDemandeIdInOrderById(Collection<Long> demandes);

    /** Tous les fichiers d'une catégorie, par exemple les factures. */
    List<FichierReparation> findByCategorieOrderById(CategorieFichierReparation categorie);

    long countByDemandeId(Long demandeId);
}
