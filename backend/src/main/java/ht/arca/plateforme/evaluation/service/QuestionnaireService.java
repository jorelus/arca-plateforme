package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.evaluation.depot.CampagneDepot;
import ht.arca.plateforme.evaluation.depot.QuestionnaireDepot;
import ht.arca.plateforme.evaluation.domaine.Question;
import ht.arca.plateforme.evaluation.domaine.Questionnaire;
import ht.arca.plateforme.evaluation.domaine.Repondant;
import ht.arca.plateforme.evaluation.domaine.Rubrique;
import ht.arca.plateforme.evaluation.domaine.TypeQuestion;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Questionnaires d'évaluation. Les évaluations gardent une copie de leurs questions : modifier un
 * questionnaire ne vaut que pour les évaluations créées ensuite.
 */
@Service
public class QuestionnaireService {

    private final QuestionnaireDepot questionnaires;
    private final CampagneDepot campagnes;
    private final JournalAudit audit;

    public QuestionnaireService(QuestionnaireDepot questionnaires, CampagneDepot campagnes, JournalAudit audit) {
        this.questionnaires = questionnaires;
        this.campagnes = campagnes;
        this.audit = audit;
    }

    public record SaisieQuestion(Rubrique rubrique, String libelle, TypeQuestion type, Repondant repondant,
                                 boolean obligatoire) {
    }

    public record Saisie(String intitule, String description, boolean actif, List<SaisieQuestion> questions,
                         Integer version) {
    }

    @Transactional(readOnly = true)
    public List<Questionnaire> tous() {
        return questionnaires.tous();
    }

    /** Crée un questionnaire. */
    @Transactional
    public Questionnaire creer(Saisie s) {
        Questionnaire q = new Questionnaire();
        appliquer(q, s);
        questionnaires.saveAndFlush(q);
        tracer(q, ActionAudit.CREATION, "Création du questionnaire d'évaluation « " + q.getIntitule() + " »");
        return q;
    }

    /** Modifie un questionnaire. */
    @Transactional
    public Questionnaire modifier(Long id, Saisie s) {
        Questionnaire q = questionnaires.findById(id).orElseThrow(Outils::introuvable);
        Outils.verifierVersion(Questionnaire.class, q.getVersion(), s.version());
        appliquer(q, s);
        questionnaires.saveAndFlush(q);
        tracer(q, ActionAudit.MODIFICATION, "Modification du questionnaire d'évaluation « " + q.getIntitule() + " »");
        return q;
    }

    /** Supprime un questionnaire, sauf si une campagne l'utilise. */
    @Transactional
    public void supprimer(Long id) {
        Questionnaire q = questionnaires.findById(id).orElseThrow(Outils::introuvable);
        if (campagnes.existsByQuestionnaireId(id)) {
            throw new ErreurMetier("QUESTIONNAIRE_UTILISE",
                    "Une campagne utilise ce questionnaire : désactivez-le au lieu de le supprimer.");
        }
        tracer(q, ActionAudit.ANNULATION, "Suppression du questionnaire d'évaluation « " + q.getIntitule() + " »");
        questionnaires.delete(q);
    }

    /** Contrôle puis reporte la saisie ; il faut au moins une question notée par le supérieur. */
    private void appliquer(Questionnaire q, Saisie s) {
        String intitule = Outils.nettoyer(s.intitule());
        if (questionnaires.intitulePris(intitule, q.getId())) {
            throw new ErreurMetier("INTITULE_PRIS", "Un autre questionnaire porte déjà cet intitulé.");
        }
        if (s.questions().stream().noneMatch(x -> x.type() == TypeQuestion.NOTE && x.repondant().superieurRepond())) {
            throw new ErreurMetier("AUCUNE_NOTE",
                    "Prévoyez au moins une question notée par le supérieur : la note moyenne en dépend.");
        }
        List<Question> liste = new ArrayList<>();
        for (SaisieQuestion x : s.questions()) {
            liste.add(new Question(liste.size() + 1, x.rubrique(), x.libelle().trim(), x.type(), x.repondant(),
                    x.obligatoire()));
        }
        q.setIntitule(intitule);
        q.setDescription(Outils.nettoyer(s.description()));
        q.setActif(s.actif());
        q.remplacerQuestions(liste);
    }

    private void tracer(Questionnaire q, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.EVALUATION, action, resume).entite("questionnaire", q.getId())
                .apres(Map.of("intitule", q.getIntitule(), "questions", q.getQuestions().size(), "actif", q.isActif()))
                .construire());
    }
}
