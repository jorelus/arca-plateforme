package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.AttributionLicence;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux postes de licence attribués. */
public interface AttributionLicenceDepot extends JpaRepository<AttributionLicence, Long> {

    long countByLicenceIdAndDateFinIsNull(Long licenceId);

    List<AttributionLicence> findByLicenceIdAndDateFinIsNullOrderByDateDebut(Long licenceId);

    boolean existsByLicenceIdAndBienIdAndDateFinIsNull(Long licenceId, Long bienId);

    boolean existsByLicenceIdAndAgentIdAndDateFinIsNull(Long licenceId, Long agentId);

    List<AttributionLicence> findByBienIdAndDateFinIsNull(Long bienId);
}
