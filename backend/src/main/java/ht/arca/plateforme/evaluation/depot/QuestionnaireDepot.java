package ht.arca.plateforme.evaluation.depot;

import ht.arca.plateforme.evaluation.domaine.Questionnaire;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux questionnaires d'évaluation. */
public interface QuestionnaireDepot extends JpaRepository<Questionnaire, Long> {

    /** Tous les questionnaires avec leurs questions, les actifs d'abord. */
    @Query("select distinct q from Questionnaire q left join fetch q.questions order by q.actif desc, q.intitule")
    List<Questionnaire> tous();

    /** Vrai si un autre questionnaire que {@code saufId} porte cet intitulé. */
    @Query("select count(q) > 0 from Questionnaire q where lower(q.intitule) = lower(?1) and (?2 is null or q.id <> ?2)")
    boolean intitulePris(String intitule, Long saufId);
}
