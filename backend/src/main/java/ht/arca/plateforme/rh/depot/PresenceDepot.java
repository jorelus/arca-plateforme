package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Presence;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux présences saisies. */
public interface PresenceDepot extends JpaRepository<Presence, Long> {

    Optional<Presence> findByAgentIdAndDate(Long agentId, LocalDate date);

    List<Presence> findByAgentIdInAndDateBetween(Collection<Long> agentIds, LocalDate du, LocalDate au);

    List<Presence> findByAgentIdAndDateBetweenOrderByDateAsc(Long agentId, LocalDate du, LocalDate au);
}
