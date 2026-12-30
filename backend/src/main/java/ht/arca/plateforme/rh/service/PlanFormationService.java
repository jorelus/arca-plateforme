package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.FormationPrevueDepot;
import ht.arca.plateforme.rh.depot.PlanFormationDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.EtatFormationPrevue;
import ht.arca.plateforme.rh.domaine.EtatPlanFormation;
import ht.arca.plateforme.rh.domaine.FormationPrevue;
import ht.arca.plateforme.rh.domaine.NatureFormation;
import ht.arca.plateforme.rh.domaine.ParticipantFormation;
import ht.arca.plateforme.rh.domaine.PlanFormation;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plan de formation d'un exercice (décret du 17 mai 2005, art. 42 et 45) : la direction propose les formations dont le
 * service a besoin (art. 112) ; la RH en retient, en écarte ou en ajoute, puis soumet le plan ; le DG
 * l'approuve ({@link DecisionDirectionGenerale}) ; une fois la formation faite, elle s'inscrit au dossier des présents.
 *
 * <p>Une formation ajoutée après l'approbation remet le plan en préparation : elle attend une nouvelle décision, sans
 * toucher aux formations déjà approuvées. La RH ne peut ni modifier ni annuler celles-ci : seule la Direction générale
 * les annule.
 */
@Service
public class PlanFormationService {

    /** Au-delà de deux ans de service, la formation pour les besoins du service est garantie (art. 115). */
    private static final int ANNEES_DROIT_FORMATION = 2;

    private final PlanFormationDepot plans;
    private final FormationPrevueDepot formations;
    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final FormationService dossierFormations;
    private final DossierService dossiers;
    private final CalendrierConges calendrier;
    private final CloisonnementService cloisonnement;
    private final TitulairesRequetes titulaires;
    private final DecisionDirectionGenerale directionGenerale;
    private final NotificationService notifications;
    private final List<BesoinsFormation> besoins;
    private final JournalAudit audit;
    private final JdbcClient jdbc;
    private final Clock horloge;
    private final DecisionPapierService papiers;

    public PlanFormationService(PlanFormationDepot plans, FormationPrevueDepot formations, AgentDepot agents,
                                DirectionDepot directions, FormationService dossierFormations, DossierService dossiers,
                                CalendrierConges calendrier, CloisonnementService cloisonnement,
                                TitulairesRequetes titulaires, DecisionDirectionGenerale directionGenerale,
                                NotificationService notifications, List<BesoinsFormation> besoins, JournalAudit audit,
                                JdbcClient jdbc, Clock horloge,
                                DecisionPapierService papiers) {
        this.papiers = papiers;
        this.plans = plans;
        this.formations = formations;
        this.agents = agents;
        this.directions = directions;
        this.dossierFormations = dossierFormations;
        this.dossiers = dossiers;
        this.calendrier = calendrier;
        this.cloisonnement = cloisonnement;
        this.titulaires = titulaires;
        this.directionGenerale = directionGenerale;
        this.notifications = notifications;
        this.besoins = besoins;
        this.audit = audit;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** {@code participants} : agents déjà désignés, moins nombreux que {@code nombre} si d'autres restent à choisir. */
    public record Saisie(Long directionId, String intitule, String objectif, NatureFormation nature, boolean etranger,
                         String organisme, String lieu, Integer trimestre, LocalDate dateDebut, LocalDate dateFin,
                         Integer nombre, BigDecimal cout, Set<Long> participants) {
    }

    public record Organisation(String organisme, String lieu, LocalDate dateDebut, LocalDate dateFin) {
    }

    public record Present(Long agentId, boolean certificat) {
    }

    /** Le plan (vide s'il n'est pas encore commencé) et les formations visibles. */
    public record Contenu(int exercice, Optional<PlanFormation> plan, List<FormationPrevue> formations) {
    }

    /** Ce que la personne connectée peut faire du plan : l'interface n'affiche que ces boutons. */
    public record ActionsPlan(boolean proposer, boolean soumettre, boolean decider, boolean reserver,
                              boolean leverReserve, boolean reviser, boolean transmettre,
                              DecisionPapierService.SignatairePapier papier) {
    }

    public record Actions(boolean modifier, boolean supprimer, boolean retenir, boolean ecarter, boolean organiser,
                          boolean realiser, boolean annuler) {
        static final Actions AUCUNE = new Actions(false, false, false, false, false, false, false);
    }

    // Lecture -------------------------------------------------------------------------------------

    /** Exercices à proposer au choix : ceux qui ont un plan, l'exercice en cours et le suivant, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<Integer> exercices() {
        int courant = exerciceCourant();
        Set<Integer> tous = new TreeSet<>(Comparator.reverseOrder());
        tous.add(courant);
        tous.add(courant + 1);
        plans.findAll().forEach(p -> tous.add(p.getExercice()));
        return List.copyOf(tous);
    }

    public int exerciceCourant() {
        return calendrier.exercice(LocalDate.now(horloge));
    }

    @Transactional(readOnly = true)
    public Contenu contenu(int exercice) {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.FORMATION_CONSULTER);
        Optional<PlanFormation> plan = plans.findByExercice(exercice);
        return new Contenu(exercice, plan, plan.map(x -> formations.findByPlanIdOrderByTrimestreAscIdAsc(x.getId()).stream()
                .filter(f -> p.couvre(f.getDirectionId())).toList()).orElse(List.of()));
    }

    @Transactional(readOnly = true)
    public ActionsPlan actions(Contenu c) {
        boolean proposer = ouvert(c.exercice()) && !cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER).estVide();
        if (c.plan().isEmpty()) {
            return new ActionsPlan(proposer, false, false, false, false, false, false, null);
        }
        PlanFormation p = c.plan().get();
        UtilisateurConnecte moi = DossierService.connecte();
        boolean rh = composeLePlan();
        boolean dg = !cloisonnement.perimetre(PermissionsRh.FORMATION_DECIDER).estVide();
        boolean soumis = p.getEtat() == EtatPlanFormation.SOUMIS;
        return new ActionsPlan(proposer,
                rh && p.getEtat() == EtatPlanFormation.PREPARATION
                        && c.formations().stream().anyMatch(f -> f.getEtat() == EtatFormationPrevue.RETENUE),
                soumis && dg && directionGenerale.peutDecider(moi, PermissionsRh.FORMATION_DECIDER, p.getSoumisPar(), p.getReservePar()),
                soumis && dg && directionGenerale.peutReserver(moi, PermissionsRh.FORMATION_DECIDER, p.getSoumisPar(), p.getReservePar()),
                soumis && dg && directionGenerale.peutLeverReserve(moi, p.getSoumisPar(), p.getReservePar()),
                dg && revisable(p, moi), rh,
                soumis && rh ? papiers.interimaire(PermissionsRh.FORMATION_DECIDER, p.getSoumisPar(), p.getSoumisLe()).orElse(null) : null);
    }

    /** Une approbation du DGA se retire tant qu'aucune formation approuvée à ce moment n'a eu lieu. */
    private boolean revisable(PlanFormation p, UtilisateurConnecte moi) {
        return p.getEtat() == EtatPlanFormation.APPROUVE && Titre.DGA.name().equals(p.getDecideA())
                && directionGenerale.peutReviser(moi, p.getSoumisPar(), Titre.DGA)
                && approuveesEnDernier(p).stream().allMatch(f -> f.getEtat() == EtatFormationPrevue.APPROUVEE);
    }

    private List<FormationPrevue> approuveesEnDernier(PlanFormation p) {
        return toutes(p).stream().filter(f -> Objects.equals(f.getApprouveeLe(), p.getDecideLe())
                && f.getEtat() != EtatFormationPrevue.ANNULEE).toList();
    }

    @Transactional(readOnly = true)
    public Actions actions(PlanFormation p, FormationPrevue f) {
        UtilisateurConnecte moi = DossierService.connecte();
        boolean soumis = p.getEtat() == EtatPlanFormation.SOUMIS;
        boolean rh = gere(f);
        boolean mienne = moi.id().equals(f.getProposeePar());
        return switch (f.getEtat()) {
            case PROPOSEE -> new Actions(mienne || (rh && !soumis), mienne, rh && !soumis, rh, false, false, false);
            case RETENUE -> new Actions(rh && !soumis, mienne && rh && !soumis, false, rh && !soumis, false, false, false);
            case ECARTEE -> new Actions(false, false, rh && !soumis, false, false, false, false);
            case APPROUVEE -> new Actions(false, false, false, false, rh, rh, peutAnnuler(f, moi));
            case REALISEE, ANNULEE -> Actions.AUCUNE;
        };
    }

    /** Seul le DG annule une formation approuvée. */
    private boolean peutAnnuler(FormationPrevue f, UtilisateurConnecte moi) {
        if (!cloisonnement.perimetre(PermissionsRh.FORMATION_DECIDER).couvre(f.getDirectionId())) {
            return false;
        }
        return directionGenerale.titre(moi, PermissionsRh.FORMATION_DECIDER).filter(t -> t == Titre.DG).isPresent();
    }

    /** Entités pour lesquelles la personne connectée peut proposer une formation. */
    @Transactional(readOnly = true)
    public List<Direction> entites() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER);
        return directions.findAll().stream()
                .filter(d -> d.isActif() && d.getType().accueilleDesComptes() && p.couvre(d.getId())).toList();
    }

    /** Agents que la personne connectée peut désigner. */
    @Transactional(readOnly = true)
    public List<Agent> designables() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER);
        return agents.findAll().stream().filter(a -> a.getStatut() != StatutAgent.SORTI && p.couvre(a.getDirectionId()))
                .sorted(Comparator.comparing(Agent::getNomComplet, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** Vrai si l'agent est entré en service il y a moins de deux ans : signalé, jamais bloqué. */
    public boolean recent(Agent a) {
        return a.getDateEntree().plusYears(ANNEES_DROIT_FORMATION).isAfter(LocalDate.now(horloge));
    }

    /** Formations approuvées où l'agent est désigné, pour son dossier. */
    @Transactional(readOnly = true)
    public List<FormationPrevue> aVenir(Long agentId) {
        return formations.deLAgent(dossiers.visible(agentId).getId(), EtatFormationPrevue.APPROUVEE);
    }

    public int exerciceDe(FormationPrevue f) {
        return plans.findById(f.getPlanId()).orElseThrow().getExercice();
    }

    /** Besoins relevés dans les évaluations, que la personne connectée a le droit de lire et peut proposer. */
    @Transactional
    public List<BesoinsFormation.Besoin> besoins(int exercice) {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER);
        return besoins.stream().flatMap(b -> b.pourLePlan(exercice).stream()).filter(b -> p.couvre(b.directionId())).toList();
    }

    // La direction propose, la RH compose -----------------------------------------------------------

    /** Propose une formation. Celle que la RH ajoute elle-même est aussitôt retenue, sauf si le plan est chez la DG. */
    @Transactional
    public FormationPrevue proposer(int exercice, Saisie s) {
        if (!ouvert(exercice)) {
            throw new ErreurMetier("EXERCICE_FERME", "Une formation se propose pour l'exercice en cours ou le suivant.");
        }
        PlanFormation p = plans.findByExercice(exercice).orElseGet(() -> plans.saveAndFlush(new PlanFormation(exercice)));
        FormationPrevue f = new FormationPrevue(p.getId(), DossierService.connecte().id());
        remplir(p, f, s);
        boolean retenue = gere(f) && p.getEtat() != EtatPlanFormation.SOUMIS;
        if (retenue) {
            f.retenir();
        }
        formations.saveAndFlush(f);
        actualiser(p);
        tracer(ActionAudit.CREATION, retenue ? "Formation ajoutée au plan : " : "Formation proposée : ", p, f);
        if (!retenue) {
            notifications.notifierTous(rh(f.getDirectionId(), f.getProposeePar()), Module.RH, "FORMATION_PROPOSEE",
                    "Formation proposée : " + f.getIntitule(), entite(f) + " la propose pour le plan "
                            + calendrier.libelleExercice(exercice) + ". À retenir ou à écarter.", page(p));
        }
        return f;
    }

    @Transactional
    public void modifier(Long id, Saisie s, Integer version) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).modifier(), "Cette formation ne se modifie plus : la RH a répondu, ou le plan est soumis ou approuvé.");
        Textes.verifierVersion(FormationPrevue.class, f.getVersion(), version);
        remplir(p, f, s);
        formations.flush();
        tracer(ActionAudit.MODIFICATION, "Formation du plan modifiée : ", p, f);
    }

    /** Retire une formation que l'on a soi-même proposée, tant qu'elle n'est pas soumise. */
    @Transactional
    public void supprimer(Long id) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).supprimer(), "Seule la personne qui a proposé la formation la retire, avant la réponse de la RH.");
        formations.delete(f);
        actualiser(p);
        tracer(ActionAudit.ANNULATION, "Formation retirée du plan : ", p, f);
    }

    @Transactional
    public void retenir(Long id) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).retenir(), "Seule la RH retient une formation, quand le plan n'est pas chez la Direction générale.");
        f.retenir();
        actualiser(p);
        tracer(ActionAudit.MODIFICATION, "Formation retenue au plan : ", p, f);
        prevenirProposant(f, "Formation retenue : ", "La RH la soumettra à la Direction générale avec le plan.", p);
    }

    @Transactional
    public void ecarter(Long id, String motif) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).ecarter(), "Seule la RH écarte une formation, avant son approbation.");
        f.ecarter(motif(motif));
        actualiser(p);
        tracer(ActionAudit.MODIFICATION, "Formation écartée du plan : ", p, f);
        prevenirProposant(f, "Formation écartée : ", "Motif de la RH : " + f.getMotif(), p);
    }

    private void remplir(PlanFormation p, FormationPrevue f, Saisie s) {
        String intitule = PostesService.texte(s.intitule(), "Intitulé", 200);
        String objectif = PostesService.texte(s.objectif(), "Besoin du service", 1000);
        if (intitule == null || objectif == null || s.nature() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Indiquez l'intitulé, la nature de la formation et le besoin du service.");
        }
        if (s.trimestre() == null || s.trimestre() < 1 || s.trimestre() > 4) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Choisissez le trimestre prévu.");
        }
        if (s.nombre() == null || s.nombre() < 1 || s.nombre() > 999) {
            throw new ErreurMetier("NOMBRE_INVALIDE", "Nombre d'agents à former : de 1 à 999.");
        }
        BigDecimal cout = s.cout() == null ? null : s.cout().setScale(2, RoundingMode.HALF_UP);
        if (cout != null && (cout.signum() < 0 || cout.compareTo(DossierService.MONTANT_MAX) > 0)) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Coût estimé : un montant positif, en gourdes.");
        }
        Perimetre portee = cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER);
        Direction e = s.directionId() == null ? null : directions.findById(s.directionId()).filter(Direction::isActif)
                .filter(x -> x.getType().accueilleDesComptes())
                .filter(x -> portee.couvre(x.getId())).orElse(null);
        if (e == null) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez une entité de votre direction.");
        }
        Set<Long> choisis = s.participants() == null ? Set.of() : new LinkedHashSet<>(s.participants());
        if (choisis.size() > s.nombre()) {
            throw new ErreurMetier("TROP_DE_PARTICIPANTS", "Vous désignez " + choisis.size()
                    + " agents pour une formation prévue pour " + s.nombre() + ".");
        }
        // Un agent déjà désigné reste, même s'il a changé de direction depuis.
        Set<Long> deja = f.getParticipants().stream().map(ParticipantFormation::agentId).collect(Collectors.toSet());
        exigerAgents(choisis.stream().filter(a -> !deja.contains(a)).collect(Collectors.toSet()));
        f.decrire(e.getId(), intitule, objectif, s.nature(), s.etranger(), s.trimestre(), s.nombre(), cout);
        organiser(p, f, new Organisation(s.organisme(), s.lieu(), s.dateDebut(), s.dateFin()));
        f.designer(choisis);
    }

    private void exigerAgents(Set<Long> ids) {
        Perimetre portee = cloisonnement.perimetre(PermissionsRh.FORMATION_PROPOSER);
        long connus = agents.findAllById(ids).stream()
                .filter(a -> a.getStatut() != StatutAgent.SORTI && portee.couvre(a.getDirectionId())).count();
        if (connus != ids.size()) {
            throw new ErreurMetier("AGENT_INCONNU", "Choisissez des agents en poste dans votre direction.");
        }
    }

    private void organiser(PlanFormation p, FormationPrevue f, Organisation o) {
        if ((o.dateDebut() == null) != (o.dateFin() == null)) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Indiquez la date de début et la date de fin, ou aucune des deux.");
        }
        if (o.dateDebut() != null) {
            if (o.dateFin().isBefore(o.dateDebut())) {
                throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date de début.");
            }
            if (calendrier.exercice(o.dateDebut()) != p.getExercice()) {
                throw new ErreurMetier("HORS_EXERCICE", "La formation doit commencer pendant l'exercice "
                        + calendrier.libelleExercice(p.getExercice()) + ".");
            }
        }
        f.organiser(PostesService.texte(o.organisme(), "Organisme", 200), PostesService.texte(o.lieu(), "Lieu", 150),
                o.dateDebut(), o.dateFin());
    }

    /** Remet le plan en préparation dès qu'une formation attend une décision, et l'en sort quand il n'y en a plus. */
    private void actualiser(PlanFormation p) {
        formations.flush();
        if (p.getEtat() == EtatPlanFormation.SOUMIS) {
            return;
        }
        List<FormationPrevue> l = toutes(p);
        boolean aSoumettre = l.stream().anyMatch(f -> f.getEtat() == EtatFormationPrevue.RETENUE);
        boolean dejaApprouve = l.stream().anyMatch(f -> f.getApprouveeLe() != null);
        p.setEtat(!aSoumettre && dejaApprouve ? EtatPlanFormation.APPROUVE : EtatPlanFormation.PREPARATION);
        plans.flush();
    }

    // La Direction générale ----------------------------------------------------------------------------

    /** La RH soumet les formations retenues ; chacune doit avoir un coût estimé, zéro si elle est gratuite. */
    @Transactional
    public void soumettre(int exercice) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        exiger(actions(c).soumettre(), "La RH soumet le plan quand au moins une formation retenue attend une décision.");
        List<String> sansCout = c.formations().stream()
                .filter(f -> f.getEtat() == EtatFormationPrevue.RETENUE && f.getCout() == null)
                .map(FormationPrevue::getIntitule).toList();
        if (!sansCout.isEmpty()) {
            throw new ErreurMetier("COUT_MANQUANT", "Estimez d'abord le coût (0 si gratuit) de : "
                    + String.join(", ", sansCout) + ".");
        }
        p.soumettre(DossierService.connecte().id(), maintenant());
        plans.flush();
        tracer("Plan de formation soumis : ", p);
        notifications.notifierTous(directionGenerale.decideurs(PermissionsRh.FORMATION_DECIDER, p.getSoumisPar()), Module.RH, "PLAN_FORMATION_A_DECIDER",
                "Plan de formation " + calendrier.libelleExercice(exercice) + " à approuver",
                "La RH soumet le plan de formation. Vous pouvez l'approuver ou le renvoyer.", page(p));
    }

    /** Le DG approuve les formations soumises, ou renvoie le plan à la RH avec un motif. */
    @Transactional
    public void decider(int exercice, boolean approuver, String motif, Integer version) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        exiger(actions(c).decider(), p.getEtat() != EtatPlanFormation.SOUMIS ? "Ce plan n'attend pas de décision."
                : p.getReservePar() != null ? "Le DG s'est réservé ce plan."
                : "La décision revient au DG.");
        Textes.verifierVersion(PlanFormation.class, p.getVersion(), version);
        trancher(p, approuver, motif, directionGenerale.titre(DossierService.connecte(), PermissionsRh.FORMATION_DECIDER).orElseThrow().name());
    }

    /** La RH enregistre la décision que l'intérimaire extérieur du DG a signée sur papier (Orelus, 29 déc. 2026). */
    @Transactional
    public void enregistrerDecisionPapier(int exercice, boolean approuver, String motif, Integer version,
                                          DecisionPapierService.Document document) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        if (actions(c).papier() == null) {
            throw DecisionPapierService.impossible();
        }
        Textes.verifierVersion(PlanFormation.class, p.getVersion(), version);
        papiers.enregistrer(Module.RH, DecisionPapier.Objet.PLAN_FORMATION, p.getId(), papiers.jour(p.getSoumisLe()), document);
        trancher(p, approuver, motif, Titre.INTERIM.name());
    }

    @Transactional(readOnly = true)
    public DecisionPapierService.Fichier decisionPapier(int exercice) {
        PlanFormation p = contenuExistant(exercice).plan().orElseThrow();
        return papiers.ouvrir(DecisionPapier.Objet.PLAN_FORMATION, p.getId(), p.getDecideA());
    }

    private void trancher(PlanFormation p, boolean approuver, String motif, String titre) {
        Instant le = maintenant();
        List<FormationPrevue> soumises = toutes(p).stream().filter(f -> f.getEtat() == EtatFormationPrevue.RETENUE).toList();
        p.decider(DossierService.connecte().id(), le, titre, approuver ? null : motif(motif));
        if (approuver) {
            soumises.forEach(f -> f.approuver(le, titre));
        }
        plans.flush();
        String nom = "Plan de formation " + calendrier.libelleExercice(p.getExercice());
        tracer(approuver ? "Plan de formation approuvé : " : "Plan de formation renvoyé à la RH : ", p);
        String message = Titre.decisionPrise(titre) + "." + (approuver ? "" : " Motif : " + p.getMotifRenvoi());
        prevenirRhEtDecideurs(p, "PLAN_FORMATION_DECIDE", nom + (approuver ? " approuvé" : " renvoyé"), message);
        if (approuver) {
            for (FormationPrevue f : soumises) {
                prevenirProposant(f, "Formation approuvée : ", message, p);
                prevenirParticipants(f, "Formation prévue pour vous : ", "Elle est inscrite au plan "
                        + calendrier.libelleExercice(p.getExercice()) + ". La RH vous donnera les dates.");
            }
        }
    }

    /** Le DG se réserve le plan soumis, ou le rend à la file commune. */
    @Transactional
    public void reserver(int exercice, boolean reserver) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        ActionsPlan a = actions(c);
        exiger(reserver ? a.reserver() : a.leverReserve(), "Seul le DG se réserve un plan soumis ou le rend.");
        p.setReservePar(reserver ? DossierService.connecte().id() : null);
        plans.flush();
        tracer(reserver ? "Plan de formation réservé au DG : " : "Plan de formation rendu : ", p);
    }

    /** Le DG retire l'approbation donnée par le DGA : le plan revient à la RH avec un motif. */
    @Transactional
    public void reviser(int exercice, String motif) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        exiger(actions(c).reviser(), "Seul le DG revient sur une approbation du DGA, tant qu'aucune formation n'a eu lieu.");
        String m = motif(motif);
        List<FormationPrevue> concernees = approuveesEnDernier(p);
        concernees.forEach(FormationPrevue::retirerApprobation);
        p.decider(DossierService.connecte().id(), maintenant(), Titre.DG.name(), m);
        plans.flush();
        tracer("Approbation du DGA retirée par le DG : ", p);
        prevenirRhEtDecideurs(p, "PLAN_FORMATION_DECIDE", "Plan de formation " + calendrier.libelleExercice(exercice)
                + " renvoyé", "Le DG est revenu sur l'approbation du DGA. Motif : " + m);
        for (FormationPrevue f : concernees) {
            prevenirProposant(f, "Formation remise en attente : ", "Le DG a renvoyé le plan à la RH.", p);
            prevenirParticipants(f, "Formation remise en attente : ", "Le plan de formation est revenu à la RH.");
        }
    }

    /** Annule une formation approuvée : jamais la RH, qui ne revient pas sur une décision de la Direction générale. */
    @Transactional
    public void annuler(Long id, String motif) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).annuler(), "Seul le DG annule une formation approuvée.");
        f.annuler(motif(motif));
        actualiser(p);
        tracer(ActionAudit.ANNULATION, "Formation approuvée annulée : ", p, f);
        String message = "Motif : " + f.getMotif();
        notifications.notifierTous(rh(f.getDirectionId(), null), Module.RH, "FORMATION_ANNULEE",
                "Formation annulée : " + f.getIntitule(), message, page(p));
        prevenirProposant(f, "Formation annulée : ", message, p);
        prevenirParticipants(f, "Formation annulée : ", message);
    }

    // La réalisation -------------------------------------------------------------------------------------

    /** La RH précise l'organisme, le lieu et les dates d'une formation approuvée ; les agents désignés sont prévenus. */
    @Transactional
    public void organiser(Long id, Organisation o, Integer version) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).organiser(), "La RH organise une formation approuvée et pas encore réalisée.");
        Textes.verifierVersion(FormationPrevue.class, f.getVersion(), version);
        LocalDate debut = f.getDateDebut();
        LocalDate fin = f.getDateFin();
        organiser(p, f, o);
        formations.flush();
        tracer(ActionAudit.MODIFICATION, "Formation organisée : ", p, f);
        if (f.getDateDebut() != null && !(f.getDateDebut().equals(debut) && f.getDateFin().equals(fin))) {
            prevenirParticipants(f, "Dates de votre formation : ", "Du " + Textes.dateFr(f.getDateDebut()) + " au "
                    + Textes.dateFr(f.getDateFin()) + (f.getLieu() == null ? "." : ", " + f.getLieu() + "."));
        }
    }

    /**
     * Enregistre une formation faite et l'ajoute au dossier de chaque présent. La RH peut noter un présent qui n'était
     * pas désigné ; un agent désigné et absent n'a rien à son dossier.
     */
    @Transactional
    public void realiser(Long id, Organisation o, List<Present> presents) {
        FormationPrevue f = visible(id);
        PlanFormation p = plan(f);
        exiger(actions(p, f).realiser(), "La RH enregistre une formation approuvée et pas encore réalisée.");
        if (o.dateDebut() == null || o.dateFin() == null || o.dateFin().isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("FORMATION_EN_COURS", "Indiquez les dates réelles : la formation doit être terminée.");
        }
        Set<Long> ids = (presents == null ? List.<Present>of() : presents).stream().map(Present::agentId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty() || ids.contains(null) || ids.size() != presents.size()) {
            throw new ErreurMetier("PRESENTS_OBLIGATOIRES", "Cochez les agents qui ont suivi la formation, une fois chacun.");
        }
        organiser(p, f, o);
        for (Present x : presents) {
            dossierFormations.ajouter(x.agentId(), new FormationService.Saisie(f.getIntitule(), f.getOrganisme(), f.getLieu(),
                    f.getDateDebut(), f.getDateFin(), x.certificat(), null,
                    "Plan de formation " + calendrier.libelleExercice(p.getExercice())));
        }
        f.realiser(ids);
        formations.flush();
        tracer(ActionAudit.MODIFICATION, "Formation réalisée : ", p, f);
        prevenirProposant(f, "Formation réalisée : ", "Agents présents : " + ids.size() + ".", p);
    }

    /** Date de transmission du plan à l'OMRH, avec qui il est établi (art. 45). */
    @Transactional
    public void transmettre(int exercice, LocalDate le, String reference) {
        Contenu c = contenuExistant(exercice);
        PlanFormation p = c.plan().orElseThrow();
        exiger(actions(c).transmettre(), "Le suivi avec l'OMRH revient au DRH ou à un chef de service RH.");
        if (le == null || le.isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_INVALIDE", "Indiquez la date d'envoi à l'OMRH, aujourd'hui au plus tard.");
        }
        p.transmettre(le, PostesService.texte(reference, "Référence", 150));
        plans.flush();
        tracer("Plan de formation transmis à l'OMRH : ", p);
    }

    /** Chaque matin, rappelle une fois à la RH d'enregistrer une formation approuvée dont la date de fin est passée. */
    @Scheduled(cron = "${arca.rh.avis-planification:0 0 9 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int rappeler() {
        int envoyes = 0;
        for (FormationPrevue f : formations.findByEtatAndDateFinBefore(EtatFormationPrevue.APPROUVEE, LocalDate.now(horloge))) {
            if (jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES ('FORMATION_A_CLORE', ?, ?) "
                    + "ON CONFLICT DO NOTHING").params(f.getId(), f.getDateFin()).update() == 0) {
                continue;
            }
            notifications.notifierTous(rh(f.getDirectionId(), null), Module.RH, "FORMATION_A_CLORE",
                    "Formation terminée : " + f.getIntitule(), "Elle a pris fin le " + Textes.dateFr(f.getDateFin())
                            + ". Notez les agents présents pour l'inscrire à leur dossier.", page(plan(f)));
            envoyes++;
        }
        return envoyes;
    }

    // Outils ------------------------------------------------------------------------------------------

    private boolean ouvert(int exercice) {
        int courant = exerciceCourant();
        return exercice == courant || exercice == courant + 1;
    }

    /** Le plan vaut pour toute l'ARCA : seule une RH de portée générale le soumet et le transmet. */
    private boolean composeLePlan() {
        return cloisonnement.perimetre(PermissionsRh.FORMATION_GERER).touteLArca();
    }

    private boolean gere(FormationPrevue f) {
        return cloisonnement.perimetre(PermissionsRh.FORMATION_GERER).couvre(f.getDirectionId());
    }

    private Contenu contenuExistant(int exercice) {
        Contenu c = contenu(exercice);
        if (c.plan().isEmpty()) {
            throw ErreurMetier.introuvable("Aucun plan de formation pour cet exercice.");
        }
        return c;
    }

    private List<FormationPrevue> toutes(PlanFormation p) {
        return formations.findByPlanIdOrderByTrimestreAscIdAsc(p.getId());
    }

    private PlanFormation plan(FormationPrevue f) {
        return plans.findById(f.getPlanId()).orElseThrow();
    }

    private FormationPrevue visible(Long id) {
        return formations.findById(id)
                .filter(f -> cloisonnement.perimetre(PermissionsRh.FORMATION_CONSULTER).couvre(f.getDirectionId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Formation introuvable."));
    }

    private static void exiger(boolean permis, String message) {
        if (!permis) {
            throw ErreurMetier.interdit(message);
        }
    }

    private static String motif(String saisi) {
        String m = PostesService.texte(saisi, "Motif", 500);
        if (m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez le motif.");
        }
        return m;
    }

    /** À la microseconde, comme en base : la date de décision relie le plan aux formations approuvées ce jour-là. */
    private Instant maintenant() {
        return horloge.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private List<Long> rh(Long directionId, Long sauf) {
        return titulaires.titulaires(PermissionsRh.FORMATION_GERER, directionId, LocalDate.now(horloge)).stream()
                .filter(u -> !u.equals(sauf)).toList();
    }

    /** Prévient qui a soumis le plan, le reste de la RH et l'autre décideur, une fois chacun. */
    private void prevenirRhEtDecideurs(PlanFormation p, String type, String titre, String message) {
        Set<Long> ids = new LinkedHashSet<>(directionGenerale.autresDecideurs(PermissionsRh.FORMATION_DECIDER, p.getSoumisPar(), p.getDecidePar()));
        ids.add(p.getSoumisPar());
        directions.findAll().stream().filter(d -> d.getParent() == null).findFirst()
                .ifPresent(racine -> ids.addAll(rh(racine.getId(), p.getDecidePar())));
        notifications.notifierTous(List.copyOf(ids), Module.RH, type, titre, message, page(p));
    }

    /** Prévient la personne qui a proposé, sauf si c'est elle qui agit. */
    private void prevenirProposant(FormationPrevue f, String titre, String message, PlanFormation p) {
        if (!f.getProposeePar().equals(DossierService.connecte().id())) {
            notifications.notifier(f.getProposeePar(), Module.RH, "FORMATION_REPONSE", titre + f.getIntitule(), message, page(p));
        }
    }

    private void prevenirParticipants(FormationPrevue f, String titre, String message) {
        List<Long> comptes = agents.findAllById(f.getParticipants().stream().map(ParticipantFormation::agentId).toList())
                .stream().filter(a -> a.getStatut() != StatutAgent.SORTI).map(Agent::getUtilisateurId)
                .filter(Objects::nonNull).toList();
        notifications.notifierTous(comptes, Module.RH, "FORMATION_AGENT", titre + f.getIntitule(), message, "/rh/mon-dossier");
    }

    private String entite(FormationPrevue f) {
        return directions.findById(f.getDirectionId()).map(Direction::getLibelle).orElse("Une entité");
    }

    private static String page(PlanFormation p) {
        return "/rh/formations?exercice=" + p.getExercice();
    }

    private void tracer(ActionAudit action, String resume, PlanFormation p, FormationPrevue f) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + f.getIntitule())
                .entite("formation_prevue", f.getId())
                .apres(Map.of("exercice", p.getExercice(), "direction_id", f.getDirectionId(), "etat", f.getEtat().name()))
                .construire());
    }

    private void tracer(String resume, PlanFormation p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        resume + calendrier.libelleExercice(p.getExercice()))
                .entite("plan_formation", p.getId())
                .apres(Map.of("exercice", p.getExercice(), "etat", p.getEtat().name())).construire());
    }
}
