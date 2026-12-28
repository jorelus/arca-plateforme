package ht.arca.plateforme.evaluation.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.evaluation.domaine.Evaluation;
import ht.arca.plateforme.evaluation.domaine.QuestionPosee;
import ht.arca.plateforme.evaluation.domaine.Repondant;
import ht.arca.plateforme.evaluation.domaine.Rubrique;
import ht.arca.plateforme.evaluation.domaine.TypeQuestion;
import ht.arca.plateforme.evaluation.service.EvaluationService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.ConnexionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Évaluations : l'agent, son supérieur et la DRH. Ouvert à tout agent connecté ; le service ne montre
 * que les évaluations où la personne a un rôle.
 */
@RestController
@RequestMapping("/api/evaluations")
public class EvaluationControleur {

    private final EvaluationService evaluations;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final ConnexionService connexion;

    public EvaluationControleur(EvaluationService evaluations, DirectionDepot directions,
                                UtilisateurDepot utilisateurs, ConnexionService connexion) {
        this.evaluations = evaluations;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.connexion = connexion;
    }

    @GetMapping("/mes-evaluations")
    public EvaluationService.MesEvaluations mesEvaluations() {
        return evaluations.mesEvaluations();
    }

    @GetMapping("/{id:\\d+}")
    public EvaluationVue consulter(@PathVariable Long id) {
        return vue(evaluations.consulter(id));
    }

    @PutMapping("/{id:\\d+}/reponses")
    public EvaluationVue repondre(@PathVariable Long id, @Valid @RequestBody SaisieReponses s) {
        return vue(evaluations.repondre(id, versService(s.reponses()), s.envoyer()));
    }

    /** Enregistre l'évaluation du supérieur ; la rendre demande une signature (mot de passe ou code). */
    @PutMapping("/{id:\\d+}/evaluation")
    public EvaluationVue evaluer(@PathVariable Long id, @Valid @RequestBody SaisieEvaluation s) {
        if (s.rendre()) {
            confirmerIdentite(s.signature());
        }
        return vue(evaluations.evaluer(id, new EvaluationService.SaisieEvaluation(versService(s.reponses()),
                s.entretienLe(), s.appreciation(), s.objectifs(), s.besoinsFormation()), s.rendre()));
    }

    @PostMapping("/{id:\\d+}/questions")
    public EvaluationVue ajouterQuestion(@PathVariable Long id, @Valid @RequestBody SaisieQuestionPropre s) {
        return vue(evaluations.ajouterQuestion(id, s.question().versService(), s.pourTous()));
    }

    @DeleteMapping("/{id:\\d+}/questions/{questionId}")
    public EvaluationVue retirerQuestion(@PathVariable Long id, @PathVariable Long questionId) {
        return vue(evaluations.retirerQuestion(id, questionId));
    }

    @PostMapping("/{id:\\d+}/signature")
    public EvaluationVue signer(@PathVariable Long id, @Valid @RequestBody SaisieSignature s) {
        confirmerIdentite(s.signature());
        return vue(evaluations.signer(id, s.observations()));
    }

    @PostMapping("/{id:\\d+}/constat")
    @PreAuthorize("hasAuthority('EVALUATION_GERER')")
    public EvaluationVue constater(@PathVariable Long id, @Valid @RequestBody SaisieConstat s) {
        return vue(evaluations.constater(id, s.mention(), s.observations()));
    }

    @PostMapping("/{id:\\d+}/renvoi")
    @PreAuthorize("hasAuthority('EVALUATION_GERER')")
    public EvaluationVue renvoyer(@PathVariable Long id, @Valid @RequestBody SaisieRenvoi s) {
        return vue(evaluations.renvoyer(id, s.motif()));
    }

    @PutMapping("/{id:\\d+}/evaluateur")
    @PreAuthorize("hasAuthority('EVALUATION_GERER')")
    public EvaluationVue designer(@PathVariable Long id, @Valid @RequestBody SaisieEvaluateur s) {
        return vue(evaluations.designer(id, s.utilisateurId()));
    }

    /** Comptes actifs parmi lesquels la DRH désigne un évaluateur : nom et fonction seulement. */
    @GetMapping("/evaluateurs")
    @PreAuthorize("hasAuthority('EVALUATION_GERER')")
    public List<EvaluateurVue> evaluateurs() {
        return utilisateurs.findAll().stream().filter(u -> u.getStatut() == StatutUtilisateur.ACTIF)
                .sorted(Comparator.comparing((Utilisateur u) -> u.getNom().toLowerCase())
                        .thenComparing(u -> u.getPrenom().toLowerCase()))
                .map(u -> new EvaluateurVue(u.getId(), u.getNomComplet(), u.getFonction())).toList();
    }

    /** Signature électronique, dans une transaction à part pour que les échecs soient comptés. */
    private void confirmerIdentite(String signature) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        connexion.confirmerIdentite(moi.id(), signature);
    }

    private static List<EvaluationService.Reponse> versService(List<SaisieReponse> reponses) {
        return reponses == null ? List.of() : reponses.stream()
                .map(r -> new EvaluationService.Reponse(r.questionId(), r.valeur(), r.texte())).toList();
    }

    /** L'évaluation à afficher ; la partie du supérieur est vide tant que l'agent connecté n'a pas à la voir. */
    private EvaluationVue vue(EvaluationService.Detail d) {
        Evaluation e = d.evaluation();
        boolean sup = d.voitSuperieur();
        return new EvaluationVue(d.ligne(),
                directions.findById(e.getDirectionId()).map(Direction::getLibelle).orElse(null),
                e.getQuestions().stream().map(q -> QuestionPoseeVue.de(q, d.voitAgent(), sup)).toList(),
                e.getAgentSoumisLe(), sup ? e.getEntretienLe() : null, sup ? e.getAppreciation() : null,
                sup ? e.getObjectifs() : null, sup ? e.getBesoinsFormation() : null, e.getEvalueLe(), e.getSignataire(),
                e.getCodeSignature(), e.getConnaissanceLe(), e.getSignataireAgent(), e.getCodeAgent(),
                e.getObservationsAgent(), e.getMentionDrh(), d.objectifsPrecedents(), d.exercicePrecedent(), d.actions());
    }

    /** Les réponses que le lecteur n'a pas à voir sont vides. */
    public record QuestionPoseeVue(Long id, Rubrique rubrique, String libelle, TypeQuestion type, Repondant repondant,
                                   boolean obligatoire, boolean propre, Short agentValeur, String agentTexte,
                                   Short superieurValeur, String superieurTexte) {
        static QuestionPoseeVue de(QuestionPosee q, boolean voitAgent, boolean voitSuperieur) {
            return new QuestionPoseeVue(q.getId(), q.getRubrique(), q.getLibelle(), q.getType(), q.getRepondant(),
                    q.isObligatoire(), q.isPropre(), voitAgent ? q.getAgentValeur() : null,
                    voitAgent ? q.getAgentTexte() : null, voitSuperieur ? q.getSuperieurValeur() : null,
                    voitSuperieur ? q.getSuperieurTexte() : null);
        }
    }

    public record EvaluationVue(EvaluationService.Ligne resume, String direction, List<QuestionPoseeVue> questions,
                                Instant agentSoumisLe, LocalDate entretienLe, String appreciation, String objectifs,
                                String besoinsFormation, Instant evalueLe, String signataire, String codeSignature,
                                Instant connaissanceLe, String signataireAgent, String codeAgent,
                                String observationsAgent, String mentionDrh, String objectifsPrecedents,
                                String exercicePrecedent, EvaluationService.Actions actions) {
    }

    public record EvaluateurVue(Long id, String nom, String fonction) {
    }

    public record SaisieReponse(@NotNull Long questionId, Integer valeur, @Size(max = 4000) String texte) {
    }

    public record SaisieReponses(List<@Valid SaisieReponse> reponses, boolean envoyer) {
    }

    public record SaisieEvaluation(List<@Valid SaisieReponse> reponses, LocalDate entretienLe,
                                   @Size(max = 4000) String appreciation, @Size(max = 4000) String objectifs,
                                   @Size(max = 4000) String besoinsFormation, boolean rendre, String signature) {
    }

    public record SaisieQuestionPropre(@NotNull @Valid OrganisationControleur.SaisieQuestion question, boolean pourTous) {
    }

    public record SaisieSignature(@Size(max = 4000) String observations, String signature) {
    }

    public record SaisieConstat(
            @NotBlank(message = "Précisez comment l'agent a pris connaissance, ou pourquoi il n'a pas signé.")
            @Size(max = 500) String mention,
            @Size(max = 4000) String observations) {
    }

    public record SaisieRenvoi(@NotBlank(message = "Le motif est obligatoire.") @Size(max = 400) String motif) {
    }

    public record SaisieEvaluateur(@NotNull(message = "Choisissez l'évaluateur.") Long utilisateurId) {
    }
}
