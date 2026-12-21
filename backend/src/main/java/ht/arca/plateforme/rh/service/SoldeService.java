package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.DroitCongeDepot;
import ht.arca.plateforme.rh.depot.PeriodeServiceDepot;
import ht.arca.plateforme.rh.depot.SoldeCongeDepot;
import ht.arca.plateforme.rh.depot.TypeCongeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DroitConge;
import ht.arca.plateforme.rh.domaine.SoldeConge;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeConge;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Soldes de congé par exercice (RH-02, RG-18). Le droit d'un agent vient de l'échelle du type selon
 * son statut et ses années de service au début de l'exercice (décret de 2005, art. 110), à défaut du
 * droit du type ; la DRH peut l'ajuster (droit particulier, report d'un exercice précédent). Les jours pris sont ceux
 * des demandes accordées ; les jours en attente, ceux des demandes encore dans le circuit.
 */
@Service
public class SoldeService {

    private final SoldeCongeDepot soldes;
    private final TypeCongeDepot types;
    private final DemandeCongeDepot demandes;
    private final DossierService dossiers;
    private final CalendrierConges calendrier;
    private final JournalAudit audit;
    private final DroitsService droits;
    private final DroitCongeDepot echelle;
    private final PeriodeServiceDepot periodes;

    public SoldeService(SoldeCongeDepot soldes, TypeCongeDepot types, DemandeCongeDepot demandes,
                        DossierService dossiers, CalendrierConges calendrier, JournalAudit audit, DroitsService droits,
                        DroitCongeDepot echelle, PeriodeServiceDepot periodes) {
        this.echelle = echelle;
        this.periodes = periodes;
        this.soldes = soldes;
        this.types = types;
        this.demandes = demandes;
        this.dossiers = dossiers;
        this.calendrier = calendrier;
        this.audit = audit;
        this.droits = droits;
    }

    /** Solde d'un type pour un exercice. */
    /**
     * {@code anneesService} : années de service au début de l'exercice (art. 110) ; {@code ouverture} :
     * jour où les jours de l'exercice deviennent utilisables (congé annuel), le report l'étant dès le début.
     */
    /** {@code pris} comprend {@code prisHorsSiga}, les jours pris avant SIGA saisis à la reprise des soldes. */
    public record Solde(Long typeId, String type, int exercice, String libelleExercice, int acquis, int report,
                        int pris, int enAttente, int restant, int anneesService, LocalDate ouverture, int prisHorsSiga) {
    }

    /**
     * Solde d'un exercice. Congé annuel : sans ajustement de la DRH, le report est ce qui reste de
     * l'exercice précédent (cumul d'un exercice sur l'autre, Orelus 16 déc. 2026).
     */
    public Solde calculer(Agent a, TypeConge t, int exercice) {
        int acquis = droitParDefaut(a, t, exercice);
        int report = estAnnuel(t) ? reportAutomatique(a, t, exercice) : 0;
        var s = soldes.findByAgentIdAndTypeCongeIdAndExercice(a.getId(), t.getId(), exercice);
        int horsSiga = 0;
        if (s.isPresent()) {
            acquis = s.get().getJoursAcquis();
            report = s.get().getJoursReport();
            horsSiga = s.get().getJoursPrisHorsSiga();
        }
        int pris = horsSiga + demandes.joursPris(a.getId(), t.getId(), exercice, List.of(StatutConge.ACCORDEE));
        int attente = demandes.joursPris(a.getId(), t.getId(), exercice, List.of(StatutConge.EN_COURS));
        return new Solde(t.getId(), t.getLibelle(), exercice, calendrier.libelleExercice(exercice), acquis, report,
                pris, attente, acquis + report - pris, anneesService(a, exercice),
                estAnnuel(t) ? ouverture(a, exercice) : calendrier.debutExercice(exercice), horsSiga);
    }

    private LocalDate ouverture(Agent a, int exercice) {
        return a.getStatutEmploi() == StatutEmploi.CONTRACTUEL
                ? calendrier.ouvertureContractuel(exercice, a.getDateContrat() != null ? a.getDateContrat() : a.getDateEntree())
                : calendrier.ouverture(exercice, a.getDateEntree());
    }

    public static boolean estAnnuel(TypeConge t) {
        return "ANNUEL".equals(t.getCode());
    }

    /**
     * Cumul limité à deux exercices (Code du travail, art. 130) : seuls les jours non pris de
     * l'exercice précédent se reportent ; ceux des exercices plus anciens sont perdus.
     *
     * Jours non pris de l'exercice précédent (son droit, plus le report que la DRH y a saisi, moins les
     * jours accordés), si l'agent était en service pendant cet exercice.
     */
    private int reportAutomatique(Agent a, TypeConge t, int exercice) {
        // Pas de cumul de congé pour un contractuel (Orelus, 16 déc. 2026) : son contrat ne dépasse pas
        // l'exercice fiscal (décret de 2005, art. 14).
        if (a.getStatutEmploi() == StatutEmploi.CONTRACTUEL) {
            return 0;
        }
        int precedent = exercice - 1;
        if (a.getDateEntree() == null || a.getDateEntree().isAfter(calendrier.finExercice(precedent))) {
            return 0;
        }
        int acquis = droitParDefaut(a, t, precedent);
        int report = 0;
        int horsSiga = 0;
        var s = soldes.findByAgentIdAndTypeCongeIdAndExercice(a.getId(), t.getId(), precedent);
        if (s.isPresent()) {
            acquis = s.get().getJoursAcquis();
            report = s.get().getJoursReport();
            horsSiga = s.get().getJoursPrisHorsSiga();
        }
        int pris = horsSiga + demandes.joursPris(a.getId(), t.getId(), precedent, List.of(StatutConge.ACCORDEE, StatutConge.EN_COURS));
        return Math.max(0, acquis + report - pris);
    }

    private int anneesService(Agent a, int exercice) {
        return a.getDateEntree() == null ? 0 : Anciennete.calculer(a.getDateEntree(), a.getDateDepart(),
                periodes.findByAgentIdOrderByDateDebutAscIdAsc(a.getId()), calendrier.debutExercice(exercice)).annees();
    }

    /** Droit selon l'échelle (statut, années de service accomplies au début de l'exercice), sinon celui du type. */
    public int droitParDefaut(Agent a, TypeConge t, int exercice) {
        // Consultant : congé annuel « selon le contrat de chacun » (Orelus, 10 déc.), 0 si non saisi.
        if (a.getStatutEmploi() == StatutEmploi.CONSULTANT && "ANNUEL".equals(t.getCode())) {
            return a.getCongeAnnuelContrat() == null ? 0 : a.getCongeAnnuelContrat();
        }
        int annees = Anciennete.calculer(a.getDateEntree(), a.getDateDepart(),
                periodes.findByAgentIdOrderByDateDebutAscIdAsc(a.getId()), calendrier.debutExercice(exercice)).annees();
        return echelle.findFirstByTypeCongeIdAndStatutEmploiAndAnneesMinLessThanEqualOrderByAnneesMinDesc(
                        t.getId(), a.getStatutEmploi(), annees)
                .map(DroitConge::getJours)
                .orElse(t.getJoursParExercice() == null ? 0 : t.getJoursParExercice());
    }

    /** Soldes de l'agent pour l'exercice, pour chaque type à solde. Visible par l'agent et la RH. */
    @Transactional(readOnly = true)
    public List<Solde> soldes(Long agentId, Integer exercice) {
        Agent a = dossiers.visible(agentId);
        int ex = exercice != null ? exercice : calendrier.exercice(droits.aujourdhui());
        return types.findAllByOrderByLibelleAsc().stream().filter(TypeConge::isDecompteSolde)
                .map(t -> calculer(a, t, ex)).toList();
    }

    /** Une ligne de la reprise des soldes : un agent et son solde de congé annuel ; {@code saisi} si la DRH l'a repris. */
    public record LigneReprise(Long agentId, String matricule, String nomComplet, StatutEmploi statutEmploi,
                               LocalDate dateEntree, boolean saisi, Solde solde) {
    }

    /** Saisie d'une ligne de reprise. */
    public record SaisieReprise(Long agentId, int joursAcquis, int joursReport, int joursPrisHorsSiga) {
    }

    /**
     * Reprise des soldes (Orelus, 21 déc. 2026) : la DRH reprend une fois le congé annuel des agents
     * déjà en poste à l'arrivée de SIGA (report, droit, jours déjà pris hors SIGA).
     */
    @Transactional(readOnly = true)
    public List<LigneReprise> reprise(Integer exercice) {
        TypeConge t = annuel();
        int ex = exercice != null ? exercice : calendrier.exercice(droits.aujourdhui());
        return dossiers.gerables().stream()
                .sorted(java.util.Comparator.comparing(Agent::getNomComplet, String.CASE_INSENSITIVE_ORDER))
                .map(a -> new LigneReprise(a.getId(), a.getMatricule(), a.getNomComplet(), a.getStatutEmploi(),
                        a.getDateEntree(), soldes.findByAgentIdAndTypeCongeIdAndExercice(a.getId(), t.getId(), ex).isPresent(),
                        calculer(a, t, ex)))
                .toList();
    }

    /** Enregistre les lignes de la reprise (chacune tracée comme un ajustement). */
    @Transactional
    public List<LigneReprise> enregistrerReprise(int exercice, List<SaisieReprise> lignes, String observations) {
        TypeConge t = annuel();
        for (SaisieReprise l : lignes) {
            ajuster(l.agentId(), t.getId(), exercice, l.joursAcquis(), l.joursReport(), l.joursPrisHorsSiga(),
                    observations != null ? observations : "Reprise des soldes");
        }
        return reprise(exercice);
    }

    private TypeConge annuel() {
        return types.findAllByOrderByLibelleAsc().stream().filter(SoldeService::estAnnuel).findFirst()
                .orElseThrow(() -> new ErreurMetier("TYPE_INCONNU", "Type « congé annuel » introuvable."));
    }

    /** La DRH ajuste le droit d'un agent pour un exercice (droit particulier, report). Tracé. */
    @Transactional
    public Solde ajuster(Long agentId, Long typeId, int exercice, int acquis, int report, String observations) {
        return ajuster(agentId, typeId, exercice, acquis, report, null, observations);
    }

    /** Idem, avec les jours déjà pris hors SIGA ({@code null} : inchangés). */
    @Transactional
    public Solde ajuster(Long agentId, Long typeId, int exercice, int acquis, int report, Integer prisHorsSiga,
                         String observations) {
        Agent a = dossiers.gerable(agentId);
        TypeConge t = types.findById(typeId).filter(TypeConge::isDecompteSolde)
                .orElseThrow(() -> new ErreurMetier("TYPE_INCONNU", "Type de congé inconnu ou sans solde."));
        if (acquis < 0 || report < 0 || (prisHorsSiga != null && prisHorsSiga < 0)) {
            throw new ErreurMetier("JOURS_INVALIDES", "Les jours ne peuvent pas être négatifs.");
        }
        SoldeConge s = soldes.findByAgentIdAndTypeCongeIdAndExercice(a.getId(), t.getId(), exercice)
                .orElseGet(() -> new SoldeConge(a.getId(), t.getId(), exercice, acquis));
        Map<String, Object> avant = Map.of("acquis", s.getJoursAcquis(), "report", s.getJoursReport(),
                "prisHorsSiga", s.getJoursPrisHorsSiga());
        s.setJoursAcquis(acquis);
        s.setJoursReport(report);
        if (prisHorsSiga != null) {
            s.setJoursPrisHorsSiga(prisHorsSiga);
        }
        s.setObservations(Textes.nettoyer(observations));
        soldes.save(s);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Droit à congé ajusté pour l'agent " + a.getMatricule() + " (" + t.getLibelle() + ", exercice "
                                + calendrier.libelleExercice(exercice) + ")")
                .entite("solde_conge", s.getId())
                .avant(avant)
                .apres(Map.of("acquis", acquis, "report", report, "prisHorsSiga", s.getJoursPrisHorsSiga()))
                .construire());
        return calculer(a, t, exercice);
    }
}
