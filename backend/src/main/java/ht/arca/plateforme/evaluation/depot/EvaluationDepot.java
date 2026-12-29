package ht.arca.plateforme.evaluation.depot;

import ht.arca.plateforme.evaluation.domaine.Evaluation;
import ht.arca.plateforme.evaluation.domaine.StatutEvaluation;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux évaluations. */
public interface EvaluationDepot extends JpaRepository<Evaluation, Long> {

    List<Evaluation> findByCampagneId(Long campagneId);

    List<Evaluation> findByAgentIdOrderByExerciceDesc(Long agentId);

    List<Evaluation> findByEvaluateurIdOrderByExerciceDesc(Long evaluateurId);

    /** Évaluations où le supérieur a noté un besoin de formation. */
    List<Evaluation> findByExerciceInAndBesoinsFormationIsNotNull(Collection<Integer> exercices);

    /** Agents qui ont déjà une évaluation pour cet exercice. */
    @Query("select e.agentId from Evaluation e where e.exercice = ?1")
    Set<Long> agentsEvalues(int exercice);

    /** Dernière évaluation clôturée avant cet exercice : ses objectifs servent de repère. */
    Optional<Evaluation> findFirstByAgentIdAndStatutAndExerciceLessThanOrderByExerciceDesc(
            Long agentId, StatutEvaluation statut, int exercice);

    /** Lit l'évaluation en la verrouillant : deux personnes ne peuvent pas la remplir en même temps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Evaluation e where e.id = ?1")
    Optional<Evaluation> verrouiller(Long id);
}
