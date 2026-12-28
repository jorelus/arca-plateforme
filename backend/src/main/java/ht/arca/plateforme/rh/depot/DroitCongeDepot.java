package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.DroitConge;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès à l'échelle des droits à congé (statut d'emploi et ancienneté). */
public interface DroitCongeDepot extends JpaRepository<DroitConge, Long> {

    List<DroitConge> findAllByOrderByTypeCongeIdAscStatutEmploiAscAnneesMinAsc();

    /** La marche qui s'applique : la plus haute dont le seuil ne dépasse pas l'ancienneté. */
    Optional<DroitConge> findFirstByTypeCongeIdAndStatutEmploiAndAnneesMinLessThanEqualOrderByAnneesMinDesc(
            Long typeCongeId, StatutEmploi statutEmploi, int annees);
}
