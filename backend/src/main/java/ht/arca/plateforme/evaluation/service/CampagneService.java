package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.evaluation.depot.CampagneDepot;
import ht.arca.plateforme.evaluation.depot.EvaluationDepot;
import ht.arca.plateforme.evaluation.depot.QuestionnaireDepot;
import ht.arca.plateforme.evaluation.domaine.Campagne;
import ht.arca.plateforme.evaluation.domaine.Evaluation;
import ht.arca.plateforme.evaluation.domaine.QuestionPosee;
import ht.arca.plateforme.evaluation.domaine.Questionnaire;
import ht.arca.plateforme.evaluation.domaine.StatutCampagne;
import ht.arca.plateforme.evaluation.domaine.StatutEvaluation;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Campagnes annuelles d'évaluation, menées par la DRH pour toute l'ARCA. L'ouverture crée une
 * évaluation par agent concerné et désigne son supérieur immédiat d'après l'organigramme.
 */
@Service
public class CampagneService {

    private final CampagneDepot campagnes;
    private final EvaluationDepot evaluations;
    private final QuestionnaireDepot questionnaires;
    private final AgentDepot agents;
    private final SuperieurHierarchique superieurs;
    private final CalendrierConges calendrier;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public CampagneService(CampagneDepot campagnes, EvaluationDepot evaluations, QuestionnaireDepot questionnaires,
                           AgentDepot agents, SuperieurHierarchique superieurs, CalendrierConges calendrier,
                           CloisonnementService cloisonnement, DroitsService droits, NotificationService notifications,
                           JournalAudit audit, Clock horloge) {
        this.campagnes = campagnes;
        this.evaluations = evaluations;
        this.questionnaires = questionnaires;
        this.agents = agents;
        this.superieurs = superieurs;
        this.calendrier = calendrier;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(String libelle, int exercice, Long questionnaireId, LocalDate dateLimiteAgent,
                         LocalDate dateFin, Set<StatutEmploi> statutsEmploi, Integer version) {
    }

    @Transactional(readOnly = true)
    public List<Campagne> toutes() {
        return campagnes.findAllByOrderByExerciceDescIdDesc();
    }

    @Transactional(readOnly = true)
    public Campagne une(Long id) {
        return campagnes.findById(id).orElseThrow(Outils::introuvable);
    }

    /** Crée une campagne, à l'état de brouillon. */
    @Transactional
    public Campagne creer(Saisie s) {
        exigerTouteLArca(PermissionsEvaluation.GERER);
        Campagne c = new Campagne();
        appliquer(c, s);
        campagnes.saveAndFlush(c);
        tracer(c, ActionAudit.CREATION, "Création de la campagne d'évaluation « " + c.getLibelle() + " »");
        return c;
    }

    /** Une campagne ouverte ne change plus que de libellé et d'échéances. */
    @Transactional
    public Campagne modifier(Long id, Saisie s) {
        exigerTouteLArca(PermissionsEvaluation.GERER);
        Campagne c = une(id);
        Outils.verifierVersion(Campagne.class, c.getVersion(), s.version());
        if (c.getStatut() == StatutCampagne.CLOSE) {
            throw new ErreurMetier("CAMPAGNE_CLOSE", "Cette campagne est close : rouvrez-la pour la modifier.");
        }
        if (c.getStatut() == StatutCampagne.OUVERTE && (c.getExercice() != s.exercice()
                || !c.getQuestionnaireId().equals(s.questionnaireId()) || !c.getStatutsEmploi().equals(s.statutsEmploi()))) {
            throw new ErreurMetier("CAMPAGNE_OUVERTE",
                    "La campagne est ouverte : seuls son libellé et ses échéances peuvent encore changer.");
        }
        appliquer(c, s);
        campagnes.saveAndFlush(c);
        tracer(c, ActionAudit.MODIFICATION, "Modification de la campagne d'évaluation « " + c.getLibelle() + " »");
        return c;
    }

    /** Supprime une campagne encore en brouillon ; une campagne ouverte se clôture. */
    @Transactional
    public void supprimer(Long id) {
        exigerTouteLArca(PermissionsEvaluation.SUPPRIMER);
        Campagne c = une(id);
        if (c.getStatut() != StatutCampagne.BROUILLON) {
            throw new ErreurMetier("CAMPAGNE_OUVERTE", "Une campagne déjà ouverte ne se supprime pas : clôturez-la.");
        }
        tracer(c, ActionAudit.ANNULATION, "Suppression de la campagne d'évaluation « " + c.getLibelle() + " »");
        campagnes.delete(c);
    }

    /**
     * Ouvre la campagne ; déjà ouverte, ajoute les agents arrivés depuis.
     *
     * @return nombre d'évaluations créées
     */
    @Transactional
    public int ouvrir(Long id) {
        exigerTouteLArca(PermissionsEvaluation.GERER);
        Campagne c = une(id);
        if (c.getStatut() == StatutCampagne.CLOSE) {
            throw new ErreurMetier("CAMPAGNE_CLOSE", "Cette campagne est close : rouvrez-la d'abord.");
        }
        boolean premiere = c.getStatut() == StatutCampagne.BROUILLON;
        if (premiere && c.getDateLimiteAgent().isBefore(droits.aujourdhui())) {
            throw new ErreurMetier("ECHEANCE_PASSEE",
                    "La date limite de réponse des agents est déjà passée : corrigez-la avant d'ouvrir la campagne.");
        }
        Questionnaire q = questionnaires.findById(c.getQuestionnaireId()).orElseThrow(Outils::introuvable);
        Set<Long> dejaEvalues = evaluations.agentsEvalues(c.getExercice());
        Set<StatutEmploi> statuts = c.getStatutsEmploi();
        Map<Long, Integer> parEvaluateur = new HashMap<>();
        int creees = 0;
        for (Agent a : agents.enActivite(true, List.of(-1L))) {
            if (a.getStatut() != StatutAgent.ACTIF || !statuts.contains(a.getStatutEmploi())
                    || dejaEvalues.contains(a.getId()) || superieurs.estDirecteurGeneral(a)) {
                continue;
            }
            Long evaluateur = superieurs.de(a);
            // Sans compte, l'agent ne peut pas répondre en ligne : son supérieur commence directement.
            Evaluation e = new Evaluation(c, a.getId(), a.getDirectionId(), evaluateur,
                    a.getUtilisateurId() == null ? StatutEvaluation.A_EVALUER : StatutEvaluation.A_REMPLIR);
            q.getQuestions().stream().map(QuestionPosee::copie).forEach(e.getQuestions()::add);
            evaluations.save(e);
            creees++;
            if (evaluateur != null) {
                parEvaluateur.merge(evaluateur, 1, Integer::sum);
            }
            if (a.getUtilisateurId() != null) {
                notifications.notifier(a.getUtilisateurId(), Module.EVALUATION, "EVALUATION_A_REMPLIR",
                        "Votre évaluation est ouverte",
                        c.getLibelle() + " : répondez aux questions avant le " + Outils.dateFr(c.getDateLimiteAgent()) + ".",
                        "/evaluations/" + e.getId());
            }
        }
        if (premiere && creees == 0) {
            throw new ErreurMetier("AUCUN_AGENT",
                    "Aucun agent à évaluer : vérifiez les statuts choisis et l'exercice (un agent n'est évalué qu'une fois par exercice).");
        }
        if (premiere) {
            c.setStatut(StatutCampagne.OUVERTE);
            c.setOuverteLe(horloge.instant());
        }
        parEvaluateur.forEach((u, n) -> notifications.notifier(u, Module.EVALUATION, "EVALUATIONS_A_MENER",
                n + " évaluation(s) à mener", c.getLibelle() + " : " + n + " de vos subordonnés à évaluer avant le "
                        + Outils.dateFr(c.getDateFin()) + ". Vous pouvez ajouter vos propres questions.", "/evaluations"));
        tracer(c, ActionAudit.MODIFICATION, (premiere ? "Ouverture" : "Mise à jour") + " de la campagne d'évaluation « "
                + c.getLibelle() + " » : " + creees + " évaluation(s) créée(s)");
        return creees;
    }

    @Transactional
    public void clore(Long id) {
        changerStatut(id, StatutCampagne.OUVERTE, StatutCampagne.CLOSE, "Clôture");
    }

    @Transactional
    public void rouvrir(Long id) {
        changerStatut(id, StatutCampagne.CLOSE, StatutCampagne.OUVERTE, "Réouverture");
    }

    /** Rappelle à chacun ce qu'il lui reste à faire ; renvoie le nombre de personnes prévenues. */
    @Transactional
    public int relancer(Long id) {
        exigerTouteLArca(PermissionsEvaluation.GERER);
        Campagne c = une(id);
        exigerOuverte(c);
        int prevenus = 0;
        Map<Long, Integer> parEvaluateur = new HashMap<>();
        for (Evaluation e : evaluations.findByCampagneId(id)) {
            if (e.getStatut() == StatutEvaluation.A_EVALUER && e.getEvaluateurId() != null) {
                parEvaluateur.merge(e.getEvaluateurId(), 1, Integer::sum);
            } else if (e.getStatut() == StatutEvaluation.A_REMPLIR || e.getStatut() == StatutEvaluation.A_SIGNER) {
                Long compte = agents.findById(e.getAgentId()).map(Agent::getUtilisateurId).orElse(null);
                if (compte != null) {
                    boolean signer = e.getStatut() == StatutEvaluation.A_SIGNER;
                    notifications.notifier(compte, Module.EVALUATION, "EVALUATION_RAPPEL",
                            signer ? "Rappel : évaluation à signer" : "Rappel : évaluation à remplir",
                            c.getLibelle() + (signer ? " : votre supérieur a rendu son évaluation, prenez-en connaissance et signez."
                                    : " : répondez aux questions avant le " + Outils.dateFr(c.getDateLimiteAgent()) + "."),
                            "/evaluations/" + e.getId());
                    prevenus++;
                }
            }
        }
        parEvaluateur.forEach((u, n) -> notifications.notifier(u, Module.EVALUATION, "EVALUATION_RAPPEL",
                "Rappel : " + n + " évaluation(s) à mener",
                c.getLibelle() + " : à terminer avant le " + Outils.dateFr(c.getDateFin()) + ".", "/evaluations"));
        return prevenus + parEvaluateur.size();
    }

    static void exigerOuverte(Campagne c) {
        if (c.getStatut() != StatutCampagne.OUVERTE) {
            throw new ErreurMetier("CAMPAGNE_CLOSE", "Cette campagne d'évaluation n'est pas ouverte.");
        }
    }

    /** Fait passer la campagne d'un état à un autre ; refuse si elle n'est pas dans l'état de départ. */
    private void changerStatut(Long id, StatutCampagne depuis, StatutCampagne vers, String action) {
        exigerTouteLArca(PermissionsEvaluation.GERER);
        Campagne c = une(id);
        if (c.getStatut() != depuis) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "L'état de la campagne ne permet pas cette action.");
        }
        c.setStatut(vers);
        tracer(c, ActionAudit.MODIFICATION, action + " de la campagne d'évaluation « " + c.getLibelle() + " »");
    }

    /** Contrôle puis reporte la saisie. L'exercice et le questionnaire ne se contrôlent que sur un brouillon. */
    private void appliquer(Campagne c, Saisie s) {
        int courant = calendrier.exercice(droits.aujourdhui());
        if (c.getStatut() == StatutCampagne.BROUILLON && (s.exercice() > courant || s.exercice() < courant - 1)) {
            throw new ErreurMetier("EXERCICE_INVALIDE", "Choisissez l'exercice en cours ou celui qui vient de finir.");
        }
        if (s.dateFin().isBefore(s.dateLimiteAgent())) {
            throw new ErreurMetier("DATES_INVALIDES", "La fin de la campagne doit suivre la date limite de réponse des agents.");
        }
        if (c.getStatut() == StatutCampagne.BROUILLON
                && questionnaires.findById(s.questionnaireId()).filter(Questionnaire::isActif).isEmpty()) {
            throw new ErreurMetier("QUESTIONNAIRE_INVALIDE", "Choisissez un questionnaire actif.");
        }
        c.setLibelle(s.libelle().trim());
        c.setExercice(s.exercice());
        c.setQuestionnaireId(s.questionnaireId());
        c.setDateLimiteAgent(s.dateLimiteAgent());
        c.setDateFin(s.dateFin());
        c.setStatutsEmploi(s.statutsEmploi());
    }

    /** Une campagne concerne toute l'ARCA : un rôle limité à une direction ne suffit pas. */
    private void exigerTouteLArca(String permission) {
        if (!cloisonnement.perimetre(permission).touteLArca()) {
            throw ErreurMetier.interdit("Une campagne concerne toute l'ARCA : votre rôle est limité à une direction.");
        }
    }

    /** Trace l'action dans le journal d'audit. */
    private void tracer(Campagne c, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.EVALUATION, action, resume).entite("campagne_evaluation", c.getId())
                .apres(Map.of("exercice", c.getExercice(), "statut", c.getStatut().name(),
                        "date_limite_agent", c.getDateLimiteAgent().toString(), "date_fin", c.getDateFin().toString()))
                .construire());
    }
}
