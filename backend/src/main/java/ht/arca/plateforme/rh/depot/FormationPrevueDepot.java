package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.EtatFormationPrevue;
import ht.arca.plateforme.rh.domaine.FormationPrevue;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux formations d'un plan. */
public interface FormationPrevueDepot extends JpaRepository<FormationPrevue, Long> {

    List<FormationPrevue> findByPlanIdOrderByTrimestreAscIdAsc(Long planId);

    /** Formations approuvées, dates connues et passées : leur réalisation reste à enregistrer. */
    List<FormationPrevue> findByEtatAndDateFinBefore(EtatFormationPrevue etat, LocalDate jour);

    /** Formations dans cet état où l'agent est désigné. */
    @Query("select f from FormationPrevue f join f.participants p where p.agentId = ?1 and f.etat = ?2 "
            + "order by f.planId, f.trimestre, f.id")
    List<FormationPrevue> deLAgent(Long agentId, EtatFormationPrevue etat);
}
