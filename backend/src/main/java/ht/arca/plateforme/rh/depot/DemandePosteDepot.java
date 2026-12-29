package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.DemandePoste;
import ht.arca.plateforme.rh.domaine.EtatDemandePoste;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux demandes de poste. */
public interface DemandePosteDepot extends JpaRepository<DemandePoste, Long> {

    List<DemandePoste> findAllByOrderByIdDesc();

    List<DemandePoste> findByEtatIn(Collection<EtatDemandePoste> etats);

    List<DemandePoste> findByPostePrevuId(Long postePrevuId);

    boolean existsByPostePrevuIdAndEtatIn(Long postePrevuId, Collection<EtatDemandePoste> etats);
}
