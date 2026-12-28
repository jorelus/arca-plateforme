package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.evaluation.depot.CampagneDepot;
import ht.arca.plateforme.evaluation.depot.EvaluationDepot;
import ht.arca.plateforme.evaluation.domaine.Campagne;
import ht.arca.plateforme.evaluation.domaine.Evaluation;
import ht.arca.plateforme.evaluation.domaine.QuestionPosee;
import ht.arca.plateforme.evaluation.domaine.Repondant;
import ht.arca.plateforme.evaluation.domaine.Rubrique;
import ht.arca.plateforme.evaluation.domaine.StatutCampagne;
import ht.arca.plateforme.evaluation.domaine.StatutEvaluation;
import ht.arca.plateforme.evaluation.domaine.TypeQuestion;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Évaluation d'un agent (décret du 17 mai 2005, art. 71 à 75) : l'agent répond, son supérieur immédiat
 * mène l'entretien, note et fixe les objectifs, puis l'agent prend connaissance et signe.
 *
 * <p>Seuls l'agent, son évaluateur et la DRH y accèdent. Personne n'agit sur sa propre évaluation à un
 * autre titre que celui d'agent, et personne ne consulte celle de son propre supérieur. Une réponse
 * n'est visible des autres qu'une fois envoyée.
 */
@Service
public class EvaluationService {

    /** Années consécutives de résultats négatifs qui ouvrent le reclassement ou le licenciement (art. 75). */
    private static final int ANNEES_NEGATIVES = 3;

    private final EvaluationDepot evaluations;
    private final CampagneDepot campagnes;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;
    private final SuperieurHierarchique superieurs;
    private final CalendrierConges calendrier;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final BigDecimal seuilNegatif;

    public EvaluationService(EvaluationDepot evaluations, CampagneDepot campagnes, AgentDepot agents,
                             UtilisateurDepot utilisateurs, SuperieurHierarchique superieurs,
                             CalendrierConges calendrier, CloisonnementService cloisonnement, DroitsService droits,
                             NotificationService notifications, JournalAudit audit, Clock horloge,
                             @Value("${arca.evaluation.seuil-negatif:2.5}") BigDecimal seuilNegatif) {
        this.evaluations = evaluations;
        this.campagnes = campagnes;
        this.agents = agents;
        this.utilisateurs = utilisateurs;
        this.superieurs = superieurs;
        this.calendrier = calendrier;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
        this.seuilNegatif = seuilNegatif;
    }

    /** Ligne d'une liste ; la note est vide tant que le lecteur n'a pas à la connaître. */
    public record Ligne(Long id, Long campagneId, String campagne, String exercice, Long agentId, String agent,
                        String matricule, String poste, Long directionId, Long evaluateurId, String evaluateur,
                        StatutEvaluation statut, BigDecimal note, LocalDate dateLimiteAgent, LocalDate dateFin,
                        boolean campagneOuverte) {
    }

    public record MesEvaluations(List<Ligne> miennes, List<Ligne> aMener) {
    }

    /** Ce que la personne connectée peut faire (pour l'interface ; le serveur revérifie). */
    public record Actions(boolean repondre, boolean evaluer, boolean ajouterQuestion, boolean signer,
                          boolean connaissancePapier, boolean renvoyer, boolean designer) {
    }

    public record Reponse(Long questionId, Integer valeur, String texte) {
    }

    public record SaisieEvaluation(List<Reponse> reponses, LocalDate entretienLe, String appreciation,
                                   String objectifs, String besoinsFormation) {
    }

    /** Évaluation chargée pour un lecteur : ce qu'il voit et ce qu'il peut faire. */
    public record Detail(Evaluation evaluation, Ligne ligne, boolean voitAgent, boolean voitSuperieur,
                         String objectifsPrecedents, String exercicePrecedent, Actions actions) {
    }

    public record Alerte(Long agentId, String agent, Long evaluationId) {
    }

    // Lecture -----------------------------------------------------------------------------------

    /** Les évaluations de l'agent connecté, et celles qu'il doit mener comme supérieur. */
    @Transactional(readOnly = true)
    public MesEvaluations mesEvaluations() {
        UtilisateurConnecte moi = connecte();
        List<Evaluation> miennes = agents.findByUtilisateurId(moi.id())
                .map(a -> evaluations.findByAgentIdOrderByExerciceDesc(a.getId())).orElse(List.of());
        List<Long> ids = miennes.stream().map(Evaluation::getId).toList();
        List<Evaluation> aMener = evaluations.findByEvaluateurIdOrderByExerciceDesc(moi.id()).stream()
                .filter(e -> !ids.contains(e.getId())).toList();
        return new MesEvaluations(lignes(miennes, moi), lignes(aMener, moi));
    }

    /** Les évaluations d'une campagne, limitées aux entités que la personne connectée peut consulter. */
    @Transactional(readOnly = true)
    public List<Ligne> suivi(Long campagneId) {
        UtilisateurConnecte moi = connecte();
        var perimetre = cloisonnement.perimetre(PermissionsEvaluation.CONSULTER);
        return lignes(evaluations.findByCampagneId(campagneId).stream()
                .filter(e -> perimetre.couvre(e.getDirectionId())).toList(), moi);
    }

    /** Agents dont les résultats sont négatifs trois exercices de suite (art. 75), le dernier étant leur plus récent. */
    @Transactional(readOnly = true)
    public List<Alerte> troisAnneesNegatives() {
        UtilisateurConnecte moi = connecte();
        var perimetre = cloisonnement.perimetre(PermissionsEvaluation.CONSULTER);
        List<Alerte> alertes = new ArrayList<>();
        evaluations.findAll().stream()
                .filter(e -> e.getStatut() == StatutEvaluation.CLOTUREE && perimetre.couvre(e.getDirectionId()))
                .collect(Collectors.groupingBy(Evaluation::getAgentId))
                .forEach((agentId, liste) -> {
                    List<Evaluation> l = liste.stream()
                            .sorted((x, y) -> y.getExercice() - x.getExercice()).limit(ANNEES_NEGATIVES).toList();
                    if (l.size() == ANNEES_NEGATIVES
                            && l.getFirst().getExercice() - l.getLast().getExercice() == ANNEES_NEGATIVES - 1
                            && l.stream().allMatch(e -> e.getNoteMoyenne().compareTo(seuilNegatif) < 0)) {
                        Agent a = agents.findById(agentId).orElseThrow();
                        if (!estLuiMeme(a, moi) && !superieurs.dirige(a.getUtilisateurId(), moi.directionId())) {
                            alertes.add(new Alerte(agentId, a.getNomComplet(), l.getFirst().getId()));
                        }
                    }
                });
        alertes.sort(Comparator.comparing(Alerte::agent));
        return alertes;
    }

    /** Ouvre une évaluation ; la consultation par une tierce personne (la DRH par exemple) est tracée. */
    @Transactional
    public Detail consulter(Long id) {
        Acces x = acces(evaluations.findById(id).orElseThrow(Outils::introuvable));
        if (!x.estAgent && !x.estEvaluateur) {
            audit.tracerConsultation(Module.EVALUATION, "evaluation", id,
                    "Consultation de l'évaluation " + calendrier.libelleExercice(x.e.getExercice()) + " de l'agent "
                            + x.agent.getMatricule());
        }
        return detail(x);
    }

    // Réponses de l'agent -----------------------------------------------------------------------

    /** Enregistre les réponses de l'agent. Une fois envoyées, elles passent au supérieur et ne changent plus. */
    @Transactional
    public Detail repondre(Long id, List<Reponse> reponses, boolean envoyer) {
        Acces x = verrouiller(id);
        exiger(x.estAgent, "Seul l'agent évalué répond à ces questions.");
        exigerStatut(x, StatutEvaluation.A_REMPLIR);
        appliquer(x.e, reponses, true);
        if (envoyer) {
            exigerCompletes(x.e.getQuestions().stream()
                    .filter(q -> q.getRepondant().agentRepond() && q.isObligatoire() && q.sansReponseAgent()).toList());
            x.e.setAgentSoumisLe(horloge.instant());
            x.e.setStatut(StatutEvaluation.A_EVALUER);
            tracer(x, "Réponses de l'agent envoyées");
            prevenir(x.e.getEvaluateurId(), "EVALUATION_REPONSES", "Réponses reçues : " + x.agent.getNomComplet(),
                    x.agent.getNomComplet() + " a répondu à son évaluation. Fixez l'entretien, puis évaluez.", x.e);
        }
        return detail(x);
    }

    // Évaluation par le supérieur ----------------------------------------------------------------

    /** Enregistre l'évaluation du supérieur ; {@code rendre} la signe et la transmet à l'agent. */
    @Transactional
    public Detail evaluer(Long id, SaisieEvaluation s, boolean rendre) {
        Acces x = verrouiller(id);
        exiger(x.estEvaluateur, "Seul le supérieur désigné remplit cette partie.");
        CampagneService.exigerOuverte(x.campagne);
        if (x.e.getStatut() == StatutEvaluation.A_REMPLIR && delaiAgentPasse(x)) {
            // L'agent n'a pas répondu à temps : l'évaluation suit son cours, sans ses brouillons.
            x.e.getQuestions().forEach(q -> q.repondreAgent(null, null));
            x.e.setStatut(StatutEvaluation.A_EVALUER);
        }
        exigerStatut(x, StatutEvaluation.A_EVALUER);
        appliquer(x.e, s.reponses(), false);
        if (s.entretienLe() != null && s.entretienLe().isAfter(droits.aujourdhui())) {
            throw new ErreurMetier("ENTRETIEN_FUTUR", "La date de l'entretien ne peut pas être dans le futur.");
        }
        x.e.setEntretienLe(s.entretienLe());
        x.e.setAppreciation(Outils.nettoyer(s.appreciation()));
        x.e.setObjectifs(Outils.nettoyer(s.objectifs()));
        x.e.setBesoinsFormation(Outils.nettoyer(s.besoinsFormation()));
        if (rendre) {
            exigerCompletes(x.e.getQuestions().stream()
                    .filter(q -> q.getRepondant().superieurRepond() && q.isObligatoire() && q.sansReponseSuperieur()).toList());
            if (x.e.getEntretienLe() == null) {
                throw new ErreurMetier("ENTRETIEN_OBLIGATOIRE",
                        "Indiquez la date de l'entretien avec l'agent (décret du 17 mai 2005, art. 73).");
            }
            if (x.e.getAppreciation() == null) {
                throw new ErreurMetier("APPRECIATION_OBLIGATOIRE", "Rédigez l'appréciation générale.");
            }
            x.e.setNoteMoyenne(moyenne(x.e));
            x.e.setEvalueLe(horloge.instant());
            x.e.setSignataire(signataire());
            x.e.setCodeSignature(Outils.codeVerification(String.join("|", "superieur", id.toString(),
                    x.e.getNoteMoyenne().toString(), x.e.getAppreciation(), String.valueOf(x.e.getEntretienLe()),
                    x.e.getSignataire(), x.e.getEvalueLe().toString())));
            x.e.setStatut(StatutEvaluation.A_SIGNER);
            tracer(x, "Évaluation rendue par le supérieur");
            prevenir(x.agent.getUtilisateurId(), "EVALUATION_A_SIGNER", "Votre évaluation est prête",
                    "Votre supérieur a rendu son évaluation : prenez-en connaissance, ajoutez vos observations et signez.", x.e);
        }
        return detail(x);
    }

    /** Question propre au supérieur ; {@code pourTous} la pose à tous ses subordonnés de la campagne. */
    @Transactional
    public Detail ajouterQuestion(Long id, QuestionnaireService.SaisieQuestion s, boolean pourTous) {
        Acces x = verrouiller(id);
        exiger(x.estEvaluateur, "Seul le supérieur désigné ajoute des questions.");
        exigerQuestionPossible(x.e, x.campagne, s.repondant());
        ajouter(x.e, s);
        if (pourTous) {
            evaluations.findByEvaluateurIdOrderByExerciceDesc(x.moi.id()).stream()
                    .filter(e -> e.getCampagneId().equals(x.e.getCampagneId()) && !e.getId().equals(id))
                    .filter(e -> questionPossible(e, x.campagne, s.repondant()))
                    .filter(e -> !estLuiMeme(agents.findById(e.getAgentId()).orElseThrow(), x.moi))
                    .forEach(e -> ajouter(e, s));
        }
        evaluations.flush();
        tracer(x, "Question ajoutée par le supérieur" + (pourTous ? " pour tous ses subordonnés" : ""));
        return detail(x);
    }

    /** Retire une question ajoutée par le supérieur ; celles de la DRH ne se retirent pas. */
    @Transactional
    public Detail retirerQuestion(Long id, Long questionId) {
        Acces x = verrouiller(id);
        exiger(x.estEvaluateur, "Seul le supérieur désigné retire ses questions.");
        QuestionPosee q = x.e.getQuestions().stream().filter(k -> k.getId().equals(questionId)).findFirst()
                .orElseThrow(Outils::introuvable);
        if (!q.isPropre()) {
            throw new ErreurMetier("QUESTION_DRH", "Cette question vient du questionnaire de la DRH : elle ne se retire pas.");
        }
        exigerQuestionPossible(x.e, x.campagne, q.getRepondant());
        x.e.getQuestions().remove(q);
        tracer(x, "Question du supérieur retirée");
        return detail(x);
    }

    // Prise de connaissance ----------------------------------------------------------------------

    /** Signature de l'agent : il a pris connaissance, ce qui ne veut pas dire qu'il est d'accord. */
    @Transactional
    public Detail signer(Long id, String observations) {
        Acces x = verrouiller(id);
        exiger(x.estAgent, "Seul l'agent évalué signe ici.");
        exigerStatut(x, StatutEvaluation.A_SIGNER);
        x.e.setObservationsAgent(Outils.nettoyer(observations));
        x.e.setSignataireAgent(signataire());
        cloturer(x);
        x.e.setCodeAgent(Outils.codeVerification(String.join("|", "agent", id.toString(), x.e.getCodeSignature(),
                String.valueOf(x.e.getObservationsAgent()), x.e.getSignataireAgent(), x.e.getConnaissanceLe().toString())));
        prevenir(x.e.getEvaluateurId(), "EVALUATION_SIGNEE", "Évaluation signée : " + x.agent.getNomComplet(),
                x.agent.getNomComplet() + " a pris connaissance de son évaluation"
                        + (x.e.getObservationsAgent() == null ? "." : " et a ajouté des observations."), x.e);
        return detail(x);
    }

    /** Agent sans compte, ou qui n'a pas signé avant la fin de la campagne : la DRH constate et le motive. */
    @Transactional
    public Detail constater(Long id, String mention, String observations) {
        Acces x = verrouiller(id);
        exiger(x.gere, "Seule la DRH constate une prise de connaissance sur papier.");
        exigerStatut(x, StatutEvaluation.A_SIGNER);
        if (!constatPossible(x)) {
            throw new ErreurMetier("AGENT_DOIT_SIGNER",
                    "L'agent a un compte : il signe lui-même jusqu'au " + Outils.dateFr(x.campagne.getDateFin()) + ".");
        }
        x.e.setMentionDrh(mention.trim());
        x.e.setObservationsAgent(Outils.nettoyer(observations));
        cloturer(x);
        return detail(x);
    }

    /** La DRH renvoie au supérieur une évaluation à corriger, avant la signature de l'agent. */
    @Transactional
    public Detail renvoyer(Long id, String motif) {
        Acces x = verrouiller(id);
        exiger(x.gere, "Seule la DRH renvoie une évaluation au supérieur.");
        exigerStatut(x, StatutEvaluation.A_SIGNER);
        x.e.setStatut(StatutEvaluation.A_EVALUER);
        x.e.setNoteMoyenne(null);
        x.e.setEvalueLe(null);
        x.e.setSignataire(null);
        x.e.setCodeSignature(null);
        tracer(x, "Évaluation renvoyée au supérieur : " + motif.trim());
        prevenir(x.e.getEvaluateurId(), "EVALUATION_RENVOYEE", "Évaluation à corriger : " + x.agent.getNomComplet(),
                "La DRH vous renvoie cette évaluation : " + motif.trim(), x.e);
        return detail(x);
    }

    /** Désigne un autre évaluateur (poste vacant, intérim, mutation). */
    @Transactional
    public Detail designer(Long id, Long utilisateurId) {
        Acces x = verrouiller(id);
        exiger(x.gere, "Seule la DRH désigne l'évaluateur.");
        if (x.e.estRendue()) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "L'évaluation est déjà rendue : l'évaluateur ne change plus.");
        }
        CampagneService.exigerOuverte(x.campagne);
        Utilisateur u = utilisateurs.findById(utilisateurId).filter(k -> k.getStatut() == StatutUtilisateur.ACTIF)
                .orElseThrow(() -> new ErreurMetier("EVALUATEUR_INVALIDE", "Choisissez un compte actif."));
        if (u.getId().equals(x.agent.getUtilisateurId())) {
            throw new ErreurMetier("EVALUATEUR_INVALIDE", "Un agent ne s'évalue pas lui-même.");
        }
        x.e.setEvaluateurId(u.getId());
        tracer(x, "Évaluateur désigné : " + u.getNomComplet());
        prevenir(u.getId(), "EVALUATIONS_A_MENER", "Évaluation à mener : " + x.agent.getNomComplet(),
                "La DRH vous désigne pour évaluer " + x.agent.getNomComplet() + " avant le "
                        + Outils.dateFr(x.campagne.getDateFin()) + ".", x.e);
        return detail(x);
    }

    // Accès --------------------------------------------------------------------------------------

    private record Acces(Evaluation e, Agent agent, Campagne campagne, UtilisateurConnecte moi, boolean estAgent,
                         boolean estEvaluateur, boolean gere) {
    }

    private Acces verrouiller(Long id) {
        return acces(evaluations.verrouiller(id).orElseThrow(Outils::introuvable));
    }

    /** Rôle du lecteur sur cette évaluation ; aucun : elle est dite introuvable. */
    private Acces acces(Evaluation e) {
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(e.getAgentId()).orElseThrow();
        boolean estAgent = estLuiMeme(a, moi);
        boolean estEvaluateur = !estAgent && moi.id().equals(e.getEvaluateurId());
        boolean horsConflit = !estAgent && !superieurs.dirige(a.getUtilisateurId(), moi.directionId());
        boolean consulte = horsConflit && cloisonnement.perimetre(PermissionsEvaluation.CONSULTER).couvre(e.getDirectionId());
        boolean gere = horsConflit && cloisonnement.perimetre(PermissionsEvaluation.GERER).couvre(e.getDirectionId());
        if (!estAgent && !estEvaluateur && !consulte) {
            throw Outils.introuvable();
        }
        return new Acces(e, a, campagnes.findById(e.getCampagneId()).orElseThrow(), moi, estAgent, estEvaluateur, gere);
    }

    /** L'évaluation et ce que l'agent connecté peut y faire selon l'état et les délais. */
    private Detail detail(Acces x) {
        Evaluation e = x.e;
        Hibernate.initialize(e.getQuestions());
        boolean ouverte = x.campagne.getStatut() == StatutCampagne.OUVERTE;
        boolean aEvaluer = e.getStatut() == StatutEvaluation.A_EVALUER
                || (e.getStatut() == StatutEvaluation.A_REMPLIR && delaiAgentPasse(x));
        Actions actions = new Actions(
                ouverte && x.estAgent && e.getStatut() == StatutEvaluation.A_REMPLIR,
                ouverte && x.estEvaluateur && aEvaluer,
                x.estEvaluateur && questionPossible(e, x.campagne, Repondant.SUPERIEUR),
                ouverte && x.estAgent && e.getStatut() == StatutEvaluation.A_SIGNER,
                ouverte && x.gere && e.getStatut() == StatutEvaluation.A_SIGNER && constatPossible(x),
                ouverte && x.gere && e.getStatut() == StatutEvaluation.A_SIGNER,
                ouverte && x.gere && !e.estRendue());
        var precedente = evaluations.findFirstByAgentIdAndStatutAndExerciceLessThanOrderByExerciceDesc(
                e.getAgentId(), StatutEvaluation.CLOTUREE, e.getExercice());
        return new Detail(e, lignes(List.of(e), x.moi).getFirst(),
                x.estAgent || e.getAgentSoumisLe() != null,
                x.estEvaluateur || e.estRendue(),
                precedente.map(Evaluation::getObjectifs).orElse(null),
                precedente.map(p -> calendrier.libelleExercice(p.getExercice())).orElse(null), actions);
    }

    /** Prépare les lignes d'une liste, en chargeant agents, campagnes et noms en une fois. */
    private List<Ligne> lignes(List<Evaluation> liste, UtilisateurConnecte moi) {
        Map<Long, Agent> parAgent = agents.findAllById(liste.stream().map(Evaluation::getAgentId).toList()).stream()
                .collect(Collectors.toMap(Agent::getId, Function.identity()));
        Map<Long, Campagne> parCampagne = campagnes.findAllById(liste.stream().map(Evaluation::getCampagneId).distinct().toList())
                .stream().collect(Collectors.toMap(Campagne::getId, Function.identity()));
        Map<Long, String> noms = utilisateurs.findAllById(liste.stream().map(Evaluation::getEvaluateurId)
                        .filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Utilisateur::getNomComplet));
        return liste.stream().map(e -> {
            Agent a = parAgent.get(e.getAgentId());
            Campagne c = parCampagne.get(e.getCampagneId());
            boolean cache = !e.estRendue() || (!estLuiMeme(a, moi) && !moi.id().equals(e.getEvaluateurId())
                    && superieurs.dirige(a.getUtilisateurId(), moi.directionId()));
            return new Ligne(e.getId(), c.getId(), c.getLibelle(), calendrier.libelleExercice(e.getExercice()), a.getId(),
                    a.getNomComplet(), a.getMatricule(), a.getPoste(), e.getDirectionId(), e.getEvaluateurId(),
                    e.getEvaluateurId() == null ? null : noms.get(e.getEvaluateurId()), e.getStatut(),
                    cache ? null : e.getNoteMoyenne(), c.getDateLimiteAgent(), c.getDateFin(),
                    c.getStatut() == StatutCampagne.OUVERTE);
        }).sorted(Comparator.comparing(Ligne::exercice).reversed().thenComparing(l -> l.agent().toLowerCase()))
                .toList();
    }

    // Règles -------------------------------------------------------------------------------------

    private boolean delaiAgentPasse(Acces x) {
        return x.agent.getUtilisateurId() == null || droits.aujourdhui().isAfter(x.campagne.getDateLimiteAgent());
    }

    private boolean constatPossible(Acces x) {
        return x.agent.getUtilisateurId() == null || droits.aujourdhui().isAfter(x.campagne.getDateFin());
    }

    /** L'agent ne reçoit plus de question après avoir répondu ; le supérieur peut s'en ajouter jusqu'à la remise. */
    private static boolean questionPossible(Evaluation e, Campagne c, Repondant r) {
        return c.getStatut() == StatutCampagne.OUVERTE && (e.getStatut() == StatutEvaluation.A_REMPLIR
                || (e.getStatut() == StatutEvaluation.A_EVALUER && r == Repondant.SUPERIEUR));
    }

    /** Refuse de changer une question quand il est trop tard : évaluation rendue, ou réponses déjà envoyées. */
    private static void exigerQuestionPossible(Evaluation e, Campagne c, Repondant r) {
        CampagneService.exigerOuverte(c);
        if (!questionPossible(e, c, r)) {
            throw new ErreurMetier("QUESTION_TROP_TARD", e.estRendue() ? "L'évaluation est déjà rendue."
                    : "L'agent a déjà répondu : vous ne pouvez plus changer que les questions auxquelles vous répondez vous-même.");
        }
    }

    private static void ajouter(Evaluation e, QuestionnaireService.SaisieQuestion s) {
        int ordre = e.getQuestions().stream().mapToInt(QuestionPosee::getOrdre).max().orElse(0) + 1;
        e.getQuestions().add(new QuestionPosee(ordre, s.rubrique(), s.libelle().trim(), s.type(), s.repondant(),
                s.obligatoire(), true));
    }

    /** Reporte les réponses de l'agent ou du supérieur, après contrôle de la question et de la valeur. */
    private static void appliquer(Evaluation e, List<Reponse> reponses, boolean agent) {
        Map<Long, QuestionPosee> questions = e.getQuestions().stream()
                .collect(Collectors.toMap(QuestionPosee::getId, Function.identity()));
        for (Reponse r : reponses) {
            QuestionPosee q = questions.get(r.questionId());
            if (q == null || !(agent ? q.getRepondant().agentRepond() : q.getRepondant().superieurRepond())) {
                throw new ErreurMetier("QUESTION_INCONNUE", "Une réponse ne correspond à aucune question de cette évaluation.");
            }
            int min = q.getType() == TypeQuestion.NOTE ? 1 : 0;
            int max = q.getType() == TypeQuestion.NOTE ? 5 : 1;
            if (q.getType() == TypeQuestion.TEXTE ? r.valeur() != null
                    : r.valeur() != null && (r.valeur() < min || r.valeur() > max)) {
                throw new ErreurMetier("REPONSE_INVALIDE", "Réponse invalide à la question « " + q.getLibelle() + " ».");
            }
            Short valeur = r.valeur() == null ? null : r.valeur().shortValue();
            // Un texte accompagne aussi une note ou un oui/non : c'est le commentaire.
            String texte = Outils.nettoyer(r.texte());
            if (agent) {
                q.repondreAgent(valeur, texte);
            } else {
                q.repondreSuperieur(valeur, texte);
            }
        }
    }

    /** Refuse tant qu'il manque des réponses obligatoires, et dit lesquelles. */
    private static void exigerCompletes(List<QuestionPosee> manquantes) {
        if (!manquantes.isEmpty()) {
            throw new ErreurMetier("REPONSES_MANQUANTES", manquantes.size() == 1
                    ? "Il manque une réponse : « " + manquantes.getFirst().getLibelle() + " »."
                    : "Il manque " + manquantes.size() + " réponses obligatoires.")
                    .avec("questions", manquantes.stream().map(QuestionPosee::getId).toList());
        }
    }

    /** Moyenne des notes du supérieur, à deux décimales ; il en faut au moins une. */
    private static BigDecimal moyenne(Evaluation e) {
        List<Short> notes = e.getQuestions().stream()
                .filter(q -> q.getType() == TypeQuestion.NOTE && q.getSuperieurValeur() != null)
                .map(QuestionPosee::getSuperieurValeur).toList();
        if (notes.isEmpty()) {
            throw new ErreurMetier("AUCUNE_NOTE", "Notez au moins une question.");
        }
        return BigDecimal.valueOf(notes.stream().mapToInt(Short::intValue).sum())
                .divide(BigDecimal.valueOf(notes.size()), 2, RoundingMode.HALF_UP);
    }

    /** Clôture l'évaluation : l'agent l'a signée, ou la DRH a constaté qu'il en a pris connaissance. */
    private void cloturer(Acces x) {
        x.e.setConnaissanceLe(horloge.instant());
        x.e.setConnaissancePar(x.moi.id());
        x.e.setStatut(StatutEvaluation.CLOTUREE);
        tracer(x, x.estAgent ? "Évaluation signée par l'agent" : "Prise de connaissance constatée par la DRH");
    }

    /** Refuse l'action si l'évaluation n'est pas à l'étape attendue, et explique où elle en est. */
    private void exigerStatut(Acces x, StatutEvaluation attendu) {
        CampagneService.exigerOuverte(x.campagne);
        if (x.e.getStatut() != attendu) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", switch (x.e.getStatut()) {
                case A_REMPLIR -> "L'agent a jusqu'au " + Outils.dateFr(x.campagne.getDateLimiteAgent()) + " pour répondre.";
                case A_EVALUER -> "Les réponses de l'agent sont envoyées : l'évaluation attend le supérieur.";
                case A_SIGNER -> "L'évaluation est rendue : elle attend la signature de l'agent.";
                case CLOTUREE -> "Cette évaluation est clôturée.";
            });
        }
    }

    private static void exiger(boolean condition, String message) {
        if (!condition) {
            throw ErreurMetier.interdit(message);
        }
    }

    /** Nom et fonction figés à la date de la signature ; l'identité vient d'être confirmée par le contrôleur. */
    private String signataire() {
        Utilisateur u = utilisateurs.findById(connecte().id()).orElseThrow();
        return u.getNomComplet() + (u.getFonction() == null || u.getFonction().isBlank() ? "" : ", " + u.getFonction());
    }

    private void prevenir(Long destinataire, String type, String titre, String message, Evaluation e) {
        if (destinataire != null) {
            notifications.notifier(destinataire, Module.EVALUATION, type, titre, message, "/evaluations/" + e.getId());
        }
    }

    /** Le journal dit qui a fait quoi, jamais la note ni le contenu des réponses. */
    private void tracer(Acces x, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.EVALUATION, ActionAudit.MODIFICATION,
                        resume + " (agent " + x.agent.getMatricule() + ", exercice "
                                + calendrier.libelleExercice(x.e.getExercice()) + ")")
                .entite("evaluation", x.e.getId())
                .apres(Map.of("statut", x.e.getStatut().name()))
                .construire());
    }

    private static boolean estLuiMeme(Agent a, UtilisateurConnecte moi) {
        return a.getUtilisateurId() != null && a.getUtilisateurId().equals(moi.id());
    }

    /** L'agent connecté, ou un refus. */
    private static UtilisateurConnecte connecte() {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        return moi;
    }
}
