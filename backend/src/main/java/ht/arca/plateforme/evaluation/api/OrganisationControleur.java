package ht.arca.plateforme.evaluation.api;

import ht.arca.plateforme.evaluation.domaine.Campagne;
import ht.arca.plateforme.evaluation.domaine.Question;
import ht.arca.plateforme.evaluation.domaine.Questionnaire;
import ht.arca.plateforme.evaluation.domaine.Repondant;
import ht.arca.plateforme.evaluation.domaine.Rubrique;
import ht.arca.plateforme.evaluation.domaine.StatutCampagne;
import ht.arca.plateforme.evaluation.domaine.TypeQuestion;
import ht.arca.plateforme.evaluation.service.CampagneService;
import ht.arca.plateforme.evaluation.service.EvaluationService;
import ht.arca.plateforme.evaluation.service.QuestionnaireService;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.service.CalendrierConges;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Ce que la DRH organise : questionnaires, campagnes, suivi. */
@RestController
@RequestMapping("/api/evaluations")
public class OrganisationControleur {

    private static final String CONSULTER = "hasAuthority('EVALUATION_CONSULTER')";
    private static final String GERER = "hasAuthority('EVALUATION_GERER')";
    private static final String SUPPRIMER = "hasAuthority('EVALUATION_SUPPRIMER')";

    private final QuestionnaireService questionnaires;
    private final CampagneService campagnes;
    private final EvaluationService evaluations;
    private final CalendrierConges calendrier;

    public OrganisationControleur(QuestionnaireService questionnaires, CampagneService campagnes,
                                  EvaluationService evaluations, CalendrierConges calendrier) {
        this.questionnaires = questionnaires;
        this.campagnes = campagnes;
        this.evaluations = evaluations;
        this.calendrier = calendrier;
    }

    // Questionnaires ------------------------------------------------------------------------------

    @GetMapping("/questionnaires")
    @PreAuthorize(CONSULTER)
    public List<QuestionnaireVue> questionnaires() {
        return questionnaires.tous().stream().map(QuestionnaireVue::de).toList();
    }

    @PostMapping("/questionnaires")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public QuestionnaireVue creer(@Valid @RequestBody SaisieQuestionnaire s) {
        return QuestionnaireVue.de(questionnaires.creer(s.versService()));
    }

    @PutMapping("/questionnaires/{id}")
    @PreAuthorize(GERER)
    public QuestionnaireVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieQuestionnaire s) {
        return QuestionnaireVue.de(questionnaires.modifier(id, s.versService()));
    }

    @DeleteMapping("/questionnaires/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimer(@PathVariable Long id) {
        questionnaires.supprimer(id);
    }

    // Campagnes -----------------------------------------------------------------------------------

    @GetMapping("/campagnes")
    @PreAuthorize(CONSULTER)
    public List<CampagneVue> campagnes() {
        return campagnes.toutes().stream().map(this::vue).toList();
    }

    @GetMapping("/campagnes/{id}")
    @PreAuthorize(CONSULTER)
    public CampagneVue campagne(@PathVariable Long id) {
        return vue(campagnes.une(id));
    }

    @PostMapping("/campagnes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public CampagneVue creerCampagne(@Valid @RequestBody SaisieCampagne s) {
        return vue(campagnes.creer(s.versService()));
    }

    @PutMapping("/campagnes/{id}")
    @PreAuthorize(GERER)
    public CampagneVue modifierCampagne(@PathVariable Long id, @Valid @RequestBody SaisieCampagne s) {
        return vue(campagnes.modifier(id, s.versService()));
    }

    @DeleteMapping("/campagnes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerCampagne(@PathVariable Long id) {
        campagnes.supprimer(id);
    }

    /** Ouvre la campagne ou, déjà ouverte, y ajoute les agents arrivés depuis. */
    @PostMapping("/campagnes/{id}/ouverture")
    @PreAuthorize(GERER)
    public Map<String, Integer> ouvrir(@PathVariable Long id) {
        return Map.of("creees", campagnes.ouvrir(id));
    }

    @PostMapping("/campagnes/{id}/cloture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(GERER)
    public void clore(@PathVariable Long id) {
        campagnes.clore(id);
    }

    @PostMapping("/campagnes/{id}/reouverture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(GERER)
    public void rouvrir(@PathVariable Long id) {
        campagnes.rouvrir(id);
    }

    @PostMapping("/campagnes/{id}/relance")
    @PreAuthorize(GERER)
    public Map<String, Integer> relancer(@PathVariable Long id) {
        return Map.of("prevenus", campagnes.relancer(id));
    }

    @GetMapping("/campagnes/{id}/suivi")
    @PreAuthorize(CONSULTER)
    public List<EvaluationService.Ligne> suivi(@PathVariable Long id) {
        return evaluations.suivi(id);
    }

    /** Agents aux résultats négatifs trois années de suite (décret, art. 75). */
    @GetMapping("/alertes")
    @PreAuthorize(CONSULTER)
    public List<EvaluationService.Alerte> alertes() {
        return evaluations.troisAnneesNegatives();
    }

    private CampagneVue vue(Campagne c) {
        return new CampagneVue(c.getId(), c.getLibelle(), c.getExercice(), calendrier.libelleExercice(c.getExercice()),
                c.getQuestionnaireId(), c.getDateLimiteAgent(), c.getDateFin(), c.getStatutsEmploi(), c.getStatut(),
                c.getVersion());
    }

    public record QuestionVue(Long id, Rubrique rubrique, String libelle, TypeQuestion type, Repondant repondant,
                              boolean obligatoire) {
        static QuestionVue de(Question q) {
            return new QuestionVue(q.getId(), q.getRubrique(), q.getLibelle(), q.getType(), q.getRepondant(),
                    q.isObligatoire());
        }
    }

    public record QuestionnaireVue(Long id, String intitule, String description, boolean actif,
                                   List<QuestionVue> questions, int version) {
        static QuestionnaireVue de(Questionnaire q) {
            return new QuestionnaireVue(q.getId(), q.getIntitule(), q.getDescription(), q.isActif(),
                    q.getQuestions().stream().map(QuestionVue::de).toList(), q.getVersion());
        }
    }

    public record CampagneVue(Long id, String libelle, int exercice, String libelleExercice, Long questionnaireId,
                              LocalDate dateLimiteAgent, LocalDate dateFin, Set<StatutEmploi> statutsEmploi,
                              StatutCampagne statut, int version) {
    }

    public record SaisieQuestion(
            @NotNull(message = "Choisissez la rubrique.") Rubrique rubrique,
            @NotBlank(message = "Écrivez la question.") @Size(max = 500) String libelle,
            @NotNull(message = "Choisissez la forme de la réponse.") TypeQuestion type,
            @NotNull(message = "Indiquez qui répond.") Repondant repondant,
            boolean obligatoire) {
        QuestionnaireService.SaisieQuestion versService() {
            return new QuestionnaireService.SaisieQuestion(rubrique, libelle, type, repondant, obligatoire);
        }
    }

    public record SaisieQuestionnaire(
            @NotBlank(message = "L'intitulé est obligatoire.") @Size(max = 150) String intitule,
            @Size(max = 500) String description,
            boolean actif,
            @NotEmpty(message = "Ajoutez au moins une question.") @Size(max = 100) List<@Valid SaisieQuestion> questions,
            Integer version) {
        QuestionnaireService.Saisie versService() {
            return new QuestionnaireService.Saisie(intitule, description, actif,
                    questions.stream().map(SaisieQuestion::versService).toList(), version);
        }
    }

    public record SaisieCampagne(
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 150) String libelle,
            @NotNull(message = "Choisissez l'exercice.") Integer exercice,
            @NotNull(message = "Choisissez le questionnaire.") Long questionnaireId,
            @NotNull(message = "Indiquez la date limite de réponse des agents.") LocalDate dateLimiteAgent,
            @NotNull(message = "Indiquez la fin de la campagne.") LocalDate dateFin,
            @NotEmpty(message = "Choisissez au moins un statut d'emploi.") Set<StatutEmploi> statutsEmploi,
            Integer version) {
        CampagneService.Saisie versService() {
            return new CampagneService.Saisie(libelle, exercice, questionnaireId, dateLimiteAgent, dateFin,
                    statutsEmploi, version);
        }
    }
}
