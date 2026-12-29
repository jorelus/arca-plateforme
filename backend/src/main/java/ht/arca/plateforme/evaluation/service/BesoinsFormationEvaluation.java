package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.evaluation.depot.EvaluationDepot;
import ht.arca.plateforme.evaluation.domaine.Evaluation;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.service.BesoinsFormation;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Besoins de formation notés par les supérieurs dans les évaluations de l'exercice et du précédent. Mêmes limites que
 * la lecture d'une évaluation : l'évaluateur voit les siennes ; la RH voit celles de son périmètre, sauf celles de ses
 * propres supérieurs. Une lecture par la RH est inscrite au journal d'audit.
 */
@Component
public class BesoinsFormationEvaluation implements BesoinsFormation {

    private final EvaluationDepot evaluations;
    private final AgentDepot agents;
    private final SuperieurHierarchique superieurs;
    private final CloisonnementService cloisonnement;
    private final CalendrierConges calendrier;
    private final JournalAudit audit;

    public BesoinsFormationEvaluation(EvaluationDepot evaluations, AgentDepot agents, SuperieurHierarchique superieurs,
                                      CloisonnementService cloisonnement, CalendrierConges calendrier, JournalAudit audit) {
        this.evaluations = evaluations;
        this.agents = agents;
        this.superieurs = superieurs;
        this.cloisonnement = cloisonnement;
        this.calendrier = calendrier;
        this.audit = audit;
    }

    @Override
    @Transactional
    public List<Besoin> pourLePlan(int exercice) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        Perimetre p = cloisonnement.perimetre(PermissionsEvaluation.CONSULTER);
        List<Evaluation> notees = evaluations.findByExerciceInAndBesoinsFormationIsNotNull(List.of(exercice, exercice - 1))
                .stream().filter(Evaluation::estRendue).toList();
        Map<Long, Agent> parId = agents.findAllById(notees.stream().map(Evaluation::getAgentId).toList()).stream()
                .collect(Collectors.toMap(Agent::getId, Function.identity()));
        List<Besoin> besoins = new ArrayList<>();
        for (Evaluation e : notees) {
            Agent a = parId.get(e.getAgentId());
            if (a.getStatut() == StatutAgent.SORTI || moi.id().equals(a.getUtilisateurId())) {
                continue;
            }
            String origine = "Évaluation " + calendrier.libelleExercice(e.getExercice());
            if (!moi.id().equals(e.getEvaluateurId())) {
                if (!p.couvre(e.getDirectionId()) || superieurs.dirige(a.getUtilisateurId(), moi.directionId())) {
                    continue;
                }
                audit.tracerConsultation(Module.EVALUATION, "evaluation", e.getId(),
                        "Consultation du besoin de formation de l'agent " + a.getMatricule() + " (" + origine + ")");
            }
            besoins.add(new Besoin(a.getId(), a.getNomComplet(), a.getDirectionId(), e.getBesoinsFormation(), origine));
        }
        besoins.sort(Comparator.comparing(Besoin::agent).thenComparing(Besoin::origine, Comparator.reverseOrder()));
        return besoins;
    }
}
