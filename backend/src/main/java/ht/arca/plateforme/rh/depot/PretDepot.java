package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.EtatPret;
import ht.arca.plateforme.rh.domaine.Pret;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux prêts des agents. */
public interface PretDepot extends JpaRepository<Pret, Long> {

    List<Pret> findByAgentIdOrderByIdDesc(Long agentId);

    boolean existsByAgentIdAndEtatIn(Long agentId, Collection<EtatPret> etats);

    List<Pret> findTop50ByDecideAOrderByDecideLeDesc(String decideA);

    List<Pret> findByEtatInOrderById(Collection<EtatPret> etats);
}
