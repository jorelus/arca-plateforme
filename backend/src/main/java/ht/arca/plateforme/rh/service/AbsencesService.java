package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.EtapeCircuitCongeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calendrier des absences (Orelus, 28 déc. 2026 ; décret du 17 mai 2005, art. 108) : qui est en congé, ou l'a demandé,
 * dans les entités dont la personne connectée traite les demandes. Un responsable voit ainsi, avant de donner son avis,
 * qui sera déjà absent.
 */
@Service
public class AbsencesService {

    private final DemandeCongeDepot demandes;
    private final AgentDepot agents;
    private final EtapeCircuitCongeDepot circuit;
    private final CalendrierConges calendrier;
    private final CloisonnementService cloisonnement;

    public AbsencesService(DemandeCongeDepot demandes, AgentDepot agents, EtapeCircuitCongeDepot circuit,
                           CalendrierConges calendrier, CloisonnementService cloisonnement) {
        this.demandes = demandes;
        this.agents = agents;
        this.circuit = circuit;
        this.calendrier = calendrier;
        this.cloisonnement = cloisonnement;
    }

    /** Un congé accordé, ou une demande encore en circuit ({@code accordee} faux). */
    public record Absence(Long demandeId, Long agentId, String agent, Long directionId, String type, LocalDate du,
                          LocalDate au, boolean accordee) {
    }

    /** {@code effectif} : agents en activité des entités regardées, absents ou non. */
    public record Absences(LocalDate du, LocalDate au, int effectif, List<LocalDate> joursNonOuvrables,
                           List<Absence> absences) {
    }

    /** Absences d'un mois, pour toutes les entités couvertes ou pour une seule. */
    @Transactional(readOnly = true)
    public Absences duMois(YearMonth mois, Long directionId) {
        Perimetre p = perimetre();
        if (p.estVide()) {
            throw ErreurMetier.interdit("Calendrier réservé à la RH et aux responsables qui traitent les congés.");
        }
        List<Agent> visibles = agents.enActivite(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions())
                .stream().filter(a -> directionId == null || directionId.equals(a.getDirectionId())).toList();
        return absences(visibles, mois.atDay(1), mois.atEndOfMonth(), null);
    }

    /** Collègues de la même entité absents pendant une demande : ce que regarde celui qui doit donner son avis. */
    @Transactional(readOnly = true)
    public Absences pendant(Long demandeId) {
        DemandeConge d = demandes.findById(demandeId).filter(x -> perimetre().couvre(x.getDirectionId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Demande introuvable."));
        List<Agent> entite = agents.enActivite(false, List.of(d.getDirectionId()));
        return absences(entite, d.getDateDebut(), d.getDateFin(), d.getAgentId());
    }

    /** Absences de ces agents sur la période, sauf celles de {@code saufAgentId}. */
    private Absences absences(List<Agent> liste, LocalDate du, LocalDate au, Long saufAgentId) {
        Map<Long, Agent> parId = liste.stream().collect(Collectors.toMap(Agent::getId, Function.identity()));
        List<Absence> absences = parId.isEmpty() ? List.of()
                : demandes.absencesSur(parId.keySet(), du, au).stream()
                        .filter(d -> !d.getAgentId().equals(saufAgentId))
                        .map(d -> {
                            Agent a = parId.get(d.getAgentId());
                            return new Absence(d.getId(), a.getId(), a.getNomComplet(), a.getDirectionId(),
                                    d.getType().getLibelle(), d.getDateDebut(), d.getDateFin(),
                                    d.getStatut() == StatutConge.ACCORDEE);
                        })
                        .sorted(Comparator.comparing(Absence::agent, String.CASE_INSENSITIVE_ORDER)
                                .thenComparing(Absence::agentId).thenComparing(Absence::du))
                        .toList();
        return new Absences(du, au, liste.size(), calendrier.joursNonOuvrables(du, au), absences);
    }

    /** Entités dont la personne connectée traite les demandes, à une étape ou une autre du circuit. */
    private Perimetre perimetre() {
        Set<Long> directions = new HashSet<>();
        for (var etape : circuit.findAllByOrderByOrdreAsc()) {
            Perimetre p = cloisonnement.perimetre(etape.getPermission());
            if (p.touteLArca()) {
                return Perimetre.TOUTE_L_ARCA;
            }
            directions.addAll(p.directions());
        }
        return new Perimetre(false, directions);
    }
}
