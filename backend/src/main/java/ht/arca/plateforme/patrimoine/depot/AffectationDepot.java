package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Affectation;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux affectations des biens. */
public interface AffectationDepot extends JpaRepository<Affectation, Long> {

    /** L'affectation en cours d'un bien (RG-22 : une au plus). */
    Optional<Affectation> findByBienIdAndDateFinIsNull(Long bienId);

    /** Affectations en cours des biens donnés. */
    @Query("select a from Affectation a where a.bienId in ?1 and a.dateFin is null")
    List<Affectation> enCours(Collection<Long> biens);

    List<Affectation> findByBienIdOrderByDateDebutDescIdDesc(Long bienId);

    /** Biens confiés à un agent et pas encore rendus (RG-25, RG-26). */
    List<Affectation> findByAgentIdAndDateFinIsNullOrderByDateDebut(Long agentId);
}
