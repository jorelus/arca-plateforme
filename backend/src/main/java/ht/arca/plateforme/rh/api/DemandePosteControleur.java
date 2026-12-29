package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.DemandePoste;
import ht.arca.plateforme.rh.domaine.EtatDemandePoste;
import ht.arca.plateforme.rh.domaine.NatureDemandePoste;
import ht.arca.plateforme.rh.domaine.Recrutement;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.rh.service.DemandePosteService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

/** Demandes de pourvoir ou de créer un poste : la direction, la RH, puis le DG. */
@RestController
@RequestMapping("/api/rh/demandes-poste")
public class DemandePosteControleur {

    private final DemandePosteService demandes;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;
    private final DirectionDepot directions;
    private final DecisionPapierService papiers;

    public DemandePosteControleur(DemandePosteService demandes, AgentDepot agents, UtilisateurDepot utilisateurs,
                                  DirectionDepot directions,
                                  DecisionPapierService papiers) {
        this.papiers = papiers;
        this.demandes = demandes;
        this.agents = agents;
        this.utilisateurs = utilisateurs;
        this.directions = directions;
    }

    public record DemandeVue(Long id, Long directionId, String direction, NatureDemandePoste nature, Long postePrevuId,
                             String intitule, int nombre, String motif, String profil, EtatDemandePoste etat,
                             String demandeePar, Instant demandeeLe, String verifieePar, Instant verifieeLe,
                             Recrutement recrutement, Boolean budgetPrevu, String avisRh, String reserveePar,
                             String decidePar, Instant decideLe, String decideA, String motifRefus, String motifRevision,
                             LocalDate omrhLe, String omrhReference, Instant pourvueLe, List<String> retenus,
                             DemandePosteService.Actions actions, int version,
                             DecisionPapierService.Vue papier) {
    }

    public record SaisieDemande(NatureDemandePoste nature, Long postePrevuId, Long directionId, String intitule,
                                Integer nombre, String motif, String profil, Integer version) {
        DemandePosteService.Saisie saisie() {
            return new DemandePosteService.Saisie(nature, postePrevuId, directionId, intitule, nombre, motif, profil);
        }
    }

    public record Decision(boolean accorder, String motifRefus) {
    }

    public record Reserve(boolean reserver) {
    }

    public record Revision(String motif) {
    }

    public record Transmission(LocalDate le, String reference) {
    }

    public record Retenu(Long agentId) {
    }

    public record CandidatVue(Long id, String nom, String matricule, LocalDate dateEntree) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('RH_POSTE_CONSULTER')")
    public List<DemandeVue> lister() {
        return demandes.lister().stream().map(this::vue).toList();
    }

    /** Entités de sa direction, pour une création de poste. */
    @GetMapping("/entites")
    @PreAuthorize("hasAuthority('RH_POSTE_DEMANDER')")
    public List<DossierControleur.EntiteVue> entites() {
        return demandes.entites().stream().map(d -> new DossierControleur.EntiteVue(d.getId(), d.getCode(), d.getLibelle(),
                d.getType().name(), d.getParent() == null ? null : d.getParent().getId())).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('RH_POSTE_DEMANDER')")
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeVue demander(@RequestBody SaisieDemande s) {
        return vue(demandes.demander(s.saisie()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('RH_POSTE_DEMANDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void modifier(@PathVariable Long id, @RequestBody SaisieDemande s) {
        demandes.modifier(id, s.saisie(), s.version());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('RH_POSTE_DEMANDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable Long id) {
        demandes.retirer(id);
    }

    @PostMapping("/{id}/verification")
    @PreAuthorize("hasAuthority('RH_POSTE_VERIFIER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifier(@PathVariable Long id, @RequestBody DemandePosteService.Verification v) {
        demandes.verifier(id, v);
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasAuthority('RH_POSTE_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decider(@PathVariable Long id, @RequestBody Decision d) {
        demandes.decider(id, d.accorder(), d.motifRefus());
    }

    /** Décision signée sur papier par l'intérimaire extérieur du DG, avec le document. */
    @PostMapping(path = "/{id}/decision-papier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('RH_POSTE_VERIFIER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enregistrerDecisionPapier(@PathVariable Long id, @ModelAttribute SaisieDecisionPapier s) throws IOException {
        demandes.enregistrerDecisionPapier(id, s.accorder(), s.motif(), s.document());
    }

    @GetMapping("/{id}/decision-papier")
    @PreAuthorize("hasAuthority('RH_POSTE_CONSULTER')")
    public ResponseEntity<Resource> decisionPapier(@PathVariable Long id) {
        return SaisieDecisionPapier.afficher(demandes.decisionPapier(id));
    }

    @PostMapping("/{id}/reserve")
    @PreAuthorize("hasAuthority('RH_POSTE_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reserver(@PathVariable Long id, @RequestBody Reserve r) {
        demandes.reserver(id, r.reserver());
    }

    @PostMapping("/{id}/revision")
    @PreAuthorize("hasAuthority('RH_POSTE_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reviser(@PathVariable Long id, @RequestBody Revision r) {
        demandes.reviser(id, r.motif());
    }

    @PostMapping("/{id}/omrh")
    @PreAuthorize("hasAuthority('RH_POSTE_VERIFIER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transmettre(@PathVariable Long id, @RequestBody Transmission t) {
        demandes.transmettre(id, t.le(), t.reference());
    }

    @GetMapping("/{id}/candidats")
    @PreAuthorize("hasAuthority('RH_POSTE_VERIFIER')")
    public List<CandidatVue> candidats(@PathVariable Long id) {
        return demandes.candidats(id).stream()
                .map(a -> new CandidatVue(a.getId(), a.getNomComplet(), a.getMatricule(), a.getDateEntree())).toList();
    }

    @PostMapping("/{id}/retenus")
    @PreAuthorize("hasAuthority('RH_POSTE_VERIFIER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pourvoir(@PathVariable Long id, @RequestBody Retenu r) {
        demandes.pourvoir(id, r.agentId());
    }

    private DemandeVue vue(DemandePoste d) {
        return new DemandeVue(d.getId(), d.getDirectionId(),
                directions.findById(d.getDirectionId()).map(Direction::getLibelle).orElse("?"), d.getNature(),
                d.getPostePrevuId(), d.getIntitule(), d.getNombre(), d.getMotif(), d.getProfil(), d.getEtat(),
                nom(d.getDemandeePar()), d.getCreeLe(), nom(d.getVerifieePar()), d.getVerifieeLe(), d.getRecrutement(),
                d.getBudgetPrevu(), d.getAvisRh(), nom(d.getReservePar()), nom(d.getDecidePar()), d.getDecideLe(),
                d.getDecideA(), d.getMotifRefus(), d.getMotifRevision(), d.getOmrhLe(), d.getOmrhReference(),
                d.getPourvueLe(), agents.findAllById(d.getAgents()).stream().map(Agent::getNomComplet).sorted().toList(),
                demandes.actions(d), d.getVersion(), papiers.vue(DecisionPapier.Objet.POSTE, d.getId(), d.getDecideA()));
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null
                : utilisateurs.findById(utilisateurId).map(Utilisateur::getNomComplet).orElse(null);
    }
}
