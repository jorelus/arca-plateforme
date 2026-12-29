package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.EtatFormationPrevue;
import ht.arca.plateforme.rh.domaine.EtatPlanFormation;
import ht.arca.plateforme.rh.domaine.FormationPrevue;
import ht.arca.plateforme.rh.domaine.NatureFormation;
import ht.arca.plateforme.rh.domaine.ParticipantFormation;
import ht.arca.plateforme.rh.domaine.PlanFormation;
import ht.arca.plateforme.rh.service.BesoinsFormation;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.rh.service.PlanFormationService;
import ht.arca.plateforme.rh.service.PlanFormationService.Contenu;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Plan de formation : la direction propose, la RH compose et soumet, le DG approuve, la RH suit. */
@RestController
@RequestMapping("/api/rh")
public class PlanFormationControleur {

    private final PlanFormationService plans;
    private final CalendrierConges calendrier;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;
    private final DirectionDepot directions;
    private final DecisionPapierService papiers;

    public PlanFormationControleur(PlanFormationService plans, CalendrierConges calendrier, AgentDepot agents,
                                   UtilisateurDepot utilisateurs, DirectionDepot directions,
                                   DecisionPapierService papiers) {
        this.papiers = papiers;
        this.plans = plans;
        this.calendrier = calendrier;
        this.agents = agents;
        this.utilisateurs = utilisateurs;
        this.directions = directions;
    }

    public record ExerciceVue(int exercice, String libelle, boolean courant) {
    }

    public record PlanVue(int exercice, String libelle, LocalDate debut, LocalDate fin, EtatPlanFormation etat,
                          String soumisPar, Instant soumisLe, String reservePar, String decidePar, Instant decideLe,
                          String decideA, String motifRenvoi, LocalDate omrhLe, String omrhReference,
                          List<FormationVue> formations, PlanFormationService.ActionsPlan actions, Integer version,
                          DecisionPapierService.Vue papier) {
    }

    /** @param recent entré en service il y a moins de deux ans (décret, art. 115) */
    public record AgentVue(Long id, String nom, String matricule, String poste, String direction, boolean recent,
                           Boolean present) {
    }

    public record FormationVue(Long id, Long directionId, String direction, String intitule, String objectif,
                               NatureFormation nature, boolean etranger, String organisme, String lieu, int trimestre,
                               LocalDate dateDebut, LocalDate dateFin, int nombre, BigDecimal cout,
                               EtatFormationPrevue etat, String proposeePar, Instant proposeeLe, String motif,
                               List<AgentVue> participants, PlanFormationService.Actions actions, int version) {
    }

    public record FormationAVenir(Long id, String intitule, String organisme, String lieu, String exercice,
                                  int trimestre, LocalDate dateDebut, LocalDate dateFin) {
    }

    public record SaisieFormation(Long directionId, String intitule, String objectif, NatureFormation nature,
                                  boolean etranger, String organisme, String lieu, Integer trimestre,
                                  LocalDate dateDebut, LocalDate dateFin, Integer nombre, BigDecimal cout,
                                  Set<Long> participants, Integer version) {
        PlanFormationService.Saisie saisie() {
            return new PlanFormationService.Saisie(directionId, intitule, objectif, nature, etranger, organisme, lieu,
                    trimestre, dateDebut, dateFin, nombre, cout, participants);
        }
    }

    public record Organisation(String organisme, String lieu, LocalDate dateDebut, LocalDate dateFin,
                               List<PlanFormationService.Present> presents, Integer version) {
        PlanFormationService.Organisation organisation() {
            return new PlanFormationService.Organisation(organisme, lieu, dateDebut, dateFin);
        }
    }

    public record Motif(String motif) {
    }

    public record Decision(boolean approuver, String motif, Integer version) {
    }

    public record Reserve(boolean reserver) {
    }

    public record Transmission(LocalDate le, String reference) {
    }

    // Le plan -------------------------------------------------------------------------------------

    @GetMapping("/plans-formation")
    @PreAuthorize("hasAuthority('RH_FORMATION_CONSULTER')")
    public List<ExerciceVue> exercices() {
        int courant = plans.exerciceCourant();
        return plans.exercices().stream().map(e -> new ExerciceVue(e, calendrier.libelleExercice(e), e == courant)).toList();
    }

    @GetMapping("/plans-formation/{exercice}")
    @PreAuthorize("hasAuthority('RH_FORMATION_CONSULTER')")
    public PlanVue plan(@PathVariable int exercice) {
        Contenu c = plans.contenu(exercice);
        PlanFormation p = c.plan().orElseGet(() -> new PlanFormation(exercice));
        // Agents et entités lus en une fois pour tout le plan.
        Map<Long, String> entites = directions.findAll().stream()
                .collect(Collectors.toMap(Direction::getId, Direction::getLibelle));
        Map<Long, Agent> parId = agents.findAllById(c.formations().stream().flatMap(f -> f.getParticipants().stream())
                .map(ParticipantFormation::agentId).distinct().toList()).stream()
                .collect(Collectors.toMap(Agent::getId, Function.identity()));
        return new PlanVue(exercice, calendrier.libelleExercice(exercice), calendrier.debutExercice(exercice),
                calendrier.finExercice(exercice), p.getEtat(), nom(p.getSoumisPar()), p.getSoumisLe(),
                nom(p.getReservePar()), nom(p.getDecidePar()), p.getDecideLe(), p.getDecideA(), p.getMotifRenvoi(),
                p.getOmrhLe(), p.getOmrhReference(),
                c.formations().stream().map(f -> vue(p, f, entites, parId)).toList(), plans.actions(c),
                c.plan().map(PlanFormation::getVersion).orElse(null),
                papiers.vue(DecisionPapier.Objet.PLAN_FORMATION, p.getId(), p.getDecideA()));
    }

    /** Besoins de formation notés dans les évaluations (art. 73). */
    @GetMapping("/plans-formation/{exercice}/besoins")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    public List<BesoinsFormation.Besoin> besoins(@PathVariable int exercice) {
        return plans.besoins(exercice);
    }

    @PostMapping("/plans-formation/{exercice}/soumission")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void soumettre(@PathVariable int exercice) {
        plans.soumettre(exercice);
    }

    @PostMapping("/plans-formation/{exercice}/decision")
    @PreAuthorize("hasAuthority('RH_FORMATION_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decider(@PathVariable int exercice, @RequestBody Decision d) {
        plans.decider(exercice, d.approuver(), d.motif(), d.version());
    }

    /** Décision signée sur papier par l'intérimaire extérieur du DG, avec le document. */
    @PostMapping(path = "/plans-formation/{exercice}/decision-papier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enregistrerDecisionPapier(@PathVariable int exercice, @ModelAttribute SaisieDecisionPapier s) throws IOException {
        plans.enregistrerDecisionPapier(exercice, s.accorder(), s.motif(), s.version(), s.document());
    }

    @GetMapping("/plans-formation/{exercice}/decision-papier")
    @PreAuthorize("hasAuthority('RH_FORMATION_CONSULTER')")
    public ResponseEntity<Resource> decisionPapier(@PathVariable int exercice) {
        return SaisieDecisionPapier.afficher(plans.decisionPapier(exercice));
    }

    @PostMapping("/plans-formation/{exercice}/reserve")
    @PreAuthorize("hasAuthority('RH_FORMATION_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reserver(@PathVariable int exercice, @RequestBody Reserve r) {
        plans.reserver(exercice, r.reserver());
    }

    @PostMapping("/plans-formation/{exercice}/revision")
    @PreAuthorize("hasAuthority('RH_FORMATION_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reviser(@PathVariable int exercice, @RequestBody Motif m) {
        plans.reviser(exercice, m.motif());
    }

    @PostMapping("/plans-formation/{exercice}/omrh")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transmettre(@PathVariable int exercice, @RequestBody Transmission t) {
        plans.transmettre(exercice, t.le(), t.reference());
    }

    // Les formations du plan -------------------------------------------------------------------------

    @PostMapping("/plans-formation/{exercice}/formations")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> proposer(@PathVariable int exercice, @RequestBody SaisieFormation s) {
        FormationPrevue f = plans.proposer(exercice, s.saisie());
        return Map.of("id", f.getId(), "etat", f.getEtat());
    }

    /** Entités de sa direction. */
    @GetMapping("/formations-prevues/entites")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    public List<DossierControleur.EntiteVue> entites() {
        return plans.entites().stream().map(d -> new DossierControleur.EntiteVue(d.getId(), d.getCode(), d.getLibelle(),
                d.getType().name(), d.getParent() == null ? null : d.getParent().getId())).toList();
    }

    /** Agents que l'on peut désigner : nom, matricule et poste seulement. */
    @GetMapping("/formations-prevues/agents")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    public List<AgentVue> designables() {
        Map<Long, String> entites = directions.findAll().stream()
                .collect(Collectors.toMap(Direction::getId, Direction::getLibelle));
        return plans.designables().stream().map(a -> vue(a, entites, null)).toList();
    }

    @PutMapping("/formations-prevues/{id}")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void modifier(@PathVariable Long id, @RequestBody SaisieFormation s) {
        plans.modifier(id, s.saisie(), s.version());
    }

    @DeleteMapping("/formations-prevues/{id}")
    @PreAuthorize("hasAuthority('RH_FORMATION_PROPOSER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        plans.supprimer(id);
    }

    @PostMapping("/formations-prevues/{id}/retenue")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retenir(@PathVariable Long id) {
        plans.retenir(id);
    }

    @PostMapping("/formations-prevues/{id}/ecart")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ecarter(@PathVariable Long id, @RequestBody Motif m) {
        plans.ecarter(id, m.motif());
    }

    @PutMapping("/formations-prevues/{id}/organisation")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void organiser(@PathVariable Long id, @RequestBody Organisation o) {
        plans.organiser(id, o.organisation(), o.version());
    }

    @PostMapping("/formations-prevues/{id}/realisation")
    @PreAuthorize("hasAuthority('RH_FORMATION_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void realiser(@PathVariable Long id, @RequestBody Organisation o) {
        plans.realiser(id, o.organisation(), o.presents());
    }

    @PostMapping("/formations-prevues/{id}/annulation")
    @PreAuthorize("hasAuthority('RH_FORMATION_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void annuler(@PathVariable Long id, @RequestBody Motif m) {
        plans.annuler(id, m.motif());
    }

    /** Formations approuvées d'un agent : lui-même ou la RH. */
    @GetMapping("/agents/{id}/formations-a-venir")
    public List<FormationAVenir> aVenir(@PathVariable Long id) {
        return plans.aVenir(id).stream().map(f -> new FormationAVenir(f.getId(), f.getIntitule(), f.getOrganisme(),
                f.getLieu(), calendrier.libelleExercice(plans.exerciceDe(f)), f.getTrimestre(), f.getDateDebut(),
                f.getDateFin())).toList();
    }

    private FormationVue vue(PlanFormation p, FormationPrevue f, Map<Long, String> entites, Map<Long, Agent> parId) {
        return new FormationVue(f.getId(), f.getDirectionId(), entites.get(f.getDirectionId()), f.getIntitule(),
                f.getObjectif(), f.getNature(), f.isEtranger(), f.getOrganisme(), f.getLieu(), f.getTrimestre(),
                f.getDateDebut(), f.getDateFin(), f.getNombre(), f.getCout(), f.getEtat(), nom(f.getProposeePar()),
                f.getCreeLe(), f.getMotif(), f.getParticipants().stream()
                        .map(x -> vue(parId.get(x.agentId()), entites, x.present()))
                        .sorted(Comparator.comparing(AgentVue::nom)).toList(),
                plans.actions(p, f), f.getVersion());
    }

    private AgentVue vue(Agent a, Map<Long, String> entites, Boolean present) {
        return new AgentVue(a.getId(), a.getNomComplet(), a.getMatricule(), a.getPoste(), entites.get(a.getDirectionId()),
                plans.recent(a), present);
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null
                : utilisateurs.findById(utilisateurId).map(Utilisateur::getNomComplet).orElse(null);
    }
}
