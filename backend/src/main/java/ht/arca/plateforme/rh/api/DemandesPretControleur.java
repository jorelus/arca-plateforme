package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EtatPret;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.PretService;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Demandes de prêt interne qui attendent la réponse de l'utilisateur connecté : la DRH, puis le DG.
 * Eux n'ouvrent pas les dossiers (RG-20) : ils voient la demande, sans le salaire.
 */
@RestController
@RequestMapping("/api/rh/demandes-pret")
public class DemandesPretControleur {

    private static final String DECIDER = "hasAnyAuthority('RH_PRET_VISER', 'RH_PRET_DECIDER')";

    private final PretService prets;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;

    public DemandesPretControleur(PretService prets, AgentDepot agents, UtilisateurDepot utilisateurs) {
        this.utilisateurs = utilisateurs;
        this.prets = prets;
        this.agents = agents;
    }

    public record DemandePretVue(Long id, Long agentId, String agent, String matricule, String poste,
                                 EtatPret etat, BigDecimal montant, BigDecimal mensualite, Instant demandeLe,
                                 Instant viseLe, PretService.Retenue retenue, String reserveePar,
                                 PretService.Actions actions, Instant decideLe, String decidePar) {
    }

    public record DecisionPret(boolean accorder, String motifRefus) {
    }

    @PostMapping("/{pretId}/decision")
    @PreAuthorize(DECIDER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decider(@PathVariable Long pretId, @RequestBody DecisionPret d) {
        prets.decider(pretId, d.accorder(), d.motifRefus());
    }

    /** Décision signée sur papier par l'intérimaire extérieur du DG, ou par le ministre pour un prêt du DG, avec le document. */
    @PostMapping(path = "/{pretId}/decision-papier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('RH_PRET_VISER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enregistrerDecisionPapier(@PathVariable Long pretId, @ModelAttribute SaisieDecisionPapier s) throws IOException {
        prets.enregistrerDecisionPapier(pretId, s.accorder(), s.motif(), s.document());
    }

    @GetMapping("/{pretId}/decision-papier")
    public ResponseEntity<Resource> decisionPapier(@PathVariable Long pretId) {
        if (DossierService.remunerationMasquee()) {
            throw ErreurMetier.introuvable("Demande introuvable.");
        }
        return SaisieDecisionPapier.afficher(prets.decisionPapier(pretId));
    }

    public record Reserve(boolean reserver) {
    }

    /** Le DG se réserve la demande ou la rend à la file commune. */
    @PostMapping("/{pretId}/reserve")
    @PreAuthorize("hasAuthority('RH_PRET_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reserver(@PathVariable Long pretId, @RequestBody Reserve r) {
        prets.reserver(pretId, r.reserver());
    }

    public record Revision(String motif) {
    }

    /** Le DG inverse une décision du DGA. */
    @PostMapping("/{pretId}/revision")
    @PreAuthorize("hasAuthority('RH_PRET_DECIDER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reviser(@PathVariable Long pretId, @RequestBody Revision r) {
        prets.reviser(pretId, r.motif());
    }

    /** Décisions du DGA que le DG connecté peut revoir. */
    @GetMapping("/revisables")
    @PreAuthorize("hasAuthority('RH_PRET_DECIDER')")
    public List<DemandePretVue> revisables() {
        return DossierService.remunerationMasquee() ? List.of() : prets.revisables().stream().map(this::vue).toList();
    }

    @GetMapping
    @PreAuthorize(DECIDER)
    public List<DemandePretVue> aDecider() {
        if (DossierService.remunerationMasquee()) {
            return List.of();
        }
        return prets.aDecider().stream().map(this::vue).toList();
    }

    /** Une demande de prêt, avec ce que l'agent connecté peut en faire. */
    private DemandePretVue vue(Pret p) {
        Agent a = agents.findById(p.getAgentId()).orElseThrow();
        return new DemandePretVue(p.getId(), a.getId(), a.getNomComplet(), a.getMatricule(), a.getPoste(),
                p.getEtat(), p.getMontant(), p.getMensualite(), p.getCreeLe(), p.getViseLe(),
                p.getEtat() == EtatPret.DEMANDE ? prets.retenueDuMois(a.getId()) : null, nom(p.getReservePar()),
                prets.actions(p), p.getDecideLe(), nom(p.getDecidePar()));
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null
                : utilisateurs.findById(utilisateurId).map(Utilisateur::getNomComplet).orElse(null);
    }
}
