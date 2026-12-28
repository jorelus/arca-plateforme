package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Intervention;
import ht.arca.plateforme.patrimoine.domaine.Maintenance;
import ht.arca.plateforme.patrimoine.domaine.NatureMaintenance;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import ht.arca.plateforme.patrimoine.domaine.StatutIntervention;
import ht.arca.plateforme.patrimoine.service.FacturePatrimoineService;
import ht.arca.plateforme.patrimoine.service.InterventionService;
import ht.arca.plateforme.patrimoine.service.MaintenanceService;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Demandes d'intervention (INF-05, D-22) et maintenances (INF-06). */
@RestController
@RequestMapping("/api/patrimoine")
public class InterventionControleur {

    private static final String GERER = ParametresPatrimoineControleur.GERER;

    private final InterventionService interventions;
    private final MaintenanceService maintenances;
    private final BienDepot biens;
    private final UtilisateurDepot utilisateurs;
    private final FacturePatrimoineService factures;

    public InterventionControleur(InterventionService interventions, MaintenanceService maintenances, BienDepot biens,
                                  UtilisateurDepot utilisateurs, FacturePatrimoineService factures) {
        this.interventions = interventions;
        this.maintenances = maintenances;
        this.biens = biens;
        this.utilisateurs = utilisateurs;
        this.factures = factures;
    }

    // Demandes d'intervention : ouvertes à tous les agents ----------------------------------------

    @PostMapping("/interventions")
    @ResponseStatus(HttpStatus.CREATED)
    public InterventionVue demander(@RequestBody SaisieIntervention s) {
        return vue(interventions.creer(new InterventionService.Saisie(s.bienId(), s.domaine(), s.objet(),
                s.description(), s.urgente())));
    }

    @GetMapping("/mes-interventions")
    public List<InterventionVue> mesDemandes() {
        return interventions.mesDemandes().stream().map(this::vue).toList();
    }

    @GetMapping("/interventions")
    @PreAuthorize(GERER)
    public List<InterventionVue> file(@RequestParam(required = false) List<StatutIntervention> statut) {
        return interventions.file(statut).stream().map(this::vue).toList();
    }

    @GetMapping("/interventions/{id}")
    public InterventionVue consulter(@PathVariable Long id) {
        return vue(interventions.consulter(id));
    }

    @PostMapping("/interventions/{id}/prise-en-charge")
    @PreAuthorize(GERER)
    public InterventionVue prendreEnCharge(@PathVariable Long id) {
        return vue(interventions.prendreEnCharge(id));
    }

    @PostMapping("/interventions/{id}/resolution")
    @PreAuthorize(GERER)
    public InterventionVue resoudre(@PathVariable Long id, @RequestBody Texte s) {
        return vue(interventions.resoudre(id, s.texte()));
    }

    @PostMapping("/interventions/{id}/annulation")
    public InterventionVue annuler(@PathVariable Long id, @RequestBody Texte s) {
        return vue(interventions.annuler(id, s.texte()));
    }

    // Maintenances ------------------------------------------------------------------------------

    @GetMapping("/biens/{id}/maintenances")
    @PreAuthorize(ParametresPatrimoineControleur.LIRE)
    public List<MaintenanceVue> maintenances(@PathVariable Long id) {
        List<Maintenance> liste = maintenances.duBien(id);
        var nombres = factures.compter(ObjetFacture.MAINTENANCE, liste.stream().map(Maintenance::getId).toList());
        return liste.stream().map(m -> MaintenanceVue.de(m, nombres.getOrDefault(m.getId(), 0L))).toList();
    }

    @GetMapping("/biens/{id}/interventions")
    @PreAuthorize(ParametresPatrimoineControleur.LIRE)
    public List<InterventionVue> interventionsDuBien(@PathVariable Long id) {
        return interventions.duBien(id).stream().map(this::vue).toList();
    }

    @PostMapping("/biens/{id}/maintenances")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public MaintenanceVue enregistrer(@PathVariable Long id, @RequestBody SaisieMaintenance s) {
        return MaintenanceVue.de(maintenances.enregistrer(id, new MaintenanceService.Saisie(s.interventionId(),
                s.nature(), s.dateDebut(), s.dateFin(), s.prestataire(), s.description(), s.cout())), 0);
    }

    @PostMapping("/maintenances/{id}/fin")
    @PreAuthorize(GERER)
    public MaintenanceVue terminer(@PathVariable Long id, @RequestBody FinMaintenance s) {
        return MaintenanceVue.de(maintenances.terminer(id, s.dateFin(), s.cout()),
                factures.compter(ObjetFacture.MAINTENANCE, List.of(id)).getOrDefault(id, 0L));
    }

    /** Une demande d'intervention, avec le bien concerné et les noms des personnes. */
    private InterventionVue vue(Intervention i) {
        String bien = i.getBienId() == null ? null
                : biens.findById(i.getBienId()).map(b -> b.getNumeroInventaire() + " · " + b.getLibelle()).orElse(null);
        return new InterventionVue(i.getId(), i.getBienId(), bien, i.getDomaine(), i.getObjet(), i.getDescription(),
                i.isUrgente(), i.getStatut(), nom(i.getDemandeurId()), nom(i.getPrisEnChargePar()), i.getResolution(),
                i.getCreeLe(), i.getClotureeLe(), i.getVersion());
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null : utilisateurs.findById(utilisateurId).map(u -> u.getNomComplet()).orElse(null);
    }

    public record SaisieIntervention(Long bienId, Domaine domaine, String objet, String description, Boolean urgente) {
    }

    public record Texte(String texte) {
    }

    public record SaisieMaintenance(Long interventionId, NatureMaintenance nature, LocalDate dateDebut, LocalDate dateFin,
                                    String prestataire, String description, BigDecimal cout) {
    }

    public record FinMaintenance(LocalDate dateFin, BigDecimal cout) {
    }

    public record InterventionVue(Long id, Long bienId, String bien, Domaine domaine, String objet, String description,
                                  boolean urgente, StatutIntervention statut, String demandeur, String prisEnChargePar,
                                  String resolution, Instant creeLe, Instant clotureeLe, int version) {
    }

    public record MaintenanceVue(Long id, Long interventionId, NatureMaintenance nature, LocalDate dateDebut,
                                 LocalDate dateFin, String prestataire, String description, BigDecimal cout,
                                 long factures) {
        static MaintenanceVue de(Maintenance m, long factures) {
            return new MaintenanceVue(m.getId(), m.getInterventionId(), m.getNature(), m.getDateDebut(), m.getDateFin(),
                    m.getPrestataire(), m.getDescription(), m.getCout(), factures);
        }
    }
}
