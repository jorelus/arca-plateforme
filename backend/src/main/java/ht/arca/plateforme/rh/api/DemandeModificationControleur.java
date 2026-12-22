package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeModification;
import ht.arca.plateforme.rh.service.DemandeModificationService;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Demandes de modification de dossier des gestionnaires RH, tranchées par le DRH ou un chef de service RH. */
@RestController
@RequestMapping("/api/rh")
public class DemandeModificationControleur {

    private final DemandeModificationService service;
    private final AgentDepot agents;
    private final UtilisateurDepot utilisateurs;

    public DemandeModificationControleur(DemandeModificationService service, AgentDepot agents,
                                         UtilisateurDepot utilisateurs) {
        this.service = service;
        this.agents = agents;
        this.utilisateurs = utilisateurs;
    }

    public record DemandeDossier(@NotNull @Valid DossierControleur.SaisieAgent saisie, @Size(max = 500) String motif) {
    }

    public record DemandePeriode(@NotNull @Valid DossierControleur.SaisiePeriode saisie, @Size(max = 500) String motif) {
    }

    public record DemandeProche(@NotNull @Valid FamilleCarriereControleur.SaisieProche saisie,
                                @Size(max = 500) String motif) {
    }

    public record DemandeEvenement(@NotNull @Valid FamilleCarriereControleur.SaisieEvenement saisie,
                                   @Size(max = 500) String motif) {
    }

    /** {@code champs} : changements retenus (acceptation partielle) ; absent = tous. */
    public record Decision(boolean accepter, @Size(max = 500) String motifRefus, List<String> champs) {
    }

    /** Un champ que la demande change : sa valeur actuelle et la valeur demandée. */
    public record Changement(String champ, Object actuel, Object demande) {
    }

    public record DemandeVue(Long id, Long agentId, String agent, String matricule, DemandeModification.Nature nature,
                             String motif, DemandeModification.Statut statut, String demandeePar, Instant demandeeLe,
                             String decideePar, Instant decideeLe, String motifRefus, List<Changement> changements) {
    }

    @PostMapping("/agents/{id}/demandes-modification")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_MODIFICATION_PROPOSER')")
    public DemandeVue proposerDossier(@PathVariable Long id, @Valid @RequestBody DemandeDossier d) {
        return vue(service.proposerDossier(id, d.saisie().versService(), d.motif()));
    }

    @PostMapping("/agents/{id}/periodes/{periodeId}/demandes-modification")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_MODIFICATION_PROPOSER')")
    public DemandeVue proposerPeriode(@PathVariable Long id, @PathVariable Long periodeId,
                                      @Valid @RequestBody DemandePeriode d) {
        return vue(service.proposerPeriode(id, periodeId, d.saisie().versService(), d.motif()));
    }

    @PostMapping("/agents/{id}/proches/{procheId}/demandes-modification")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_MODIFICATION_PROPOSER')")
    public DemandeVue proposerProche(@PathVariable Long id, @PathVariable Long procheId,
                                     @Valid @RequestBody DemandeProche d) {
        return vue(service.proposerProche(id, procheId, d.saisie().versService(), d.motif()));
    }

    @PostMapping("/agents/{id}/carriere/{evenementId}/demandes-modification")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_MODIFICATION_PROPOSER')")
    public DemandeVue proposerEvenement(@PathVariable Long id, @PathVariable Long evenementId,
                                        @Valid @RequestBody DemandeEvenement d) {
        return vue(service.proposerEvenement(id, evenementId, d.saisie().versService(), d.motif()));
    }

    @GetMapping("/demandes-modification")
    @PreAuthorize("hasAuthority('RH_MODIFICATION_VALIDER')")
    public List<DemandeVue> aTrancher() {
        return service.aTrancher().stream().map(this::vue).toList();
    }

    @GetMapping("/agents/{id}/demandes-modification")
    @PreAuthorize("hasAnyAuthority('RH_MODIFICATION_VALIDER', 'RH_MODIFICATION_PROPOSER')")
    public List<DemandeVue> duDossier(@PathVariable Long id) {
        return service.duDossier(id).stream().map(this::vue).toList();
    }

    @PostMapping("/demandes-modification/{id}/decision")
    @PreAuthorize("hasAuthority('RH_MODIFICATION_VALIDER')")
    public DemandeVue decider(@PathVariable Long id, @RequestBody Decision d) {
        return vue(service.decider(id, d.accepter(), d.motifRefus(), d.champs()));
    }

    private DemandeVue vue(DemandeModification d) {
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        List<Changement> changements = new ArrayList<>();
        if (d.getStatut() == DemandeModification.Statut.EN_ATTENTE) {
            Map<String, Object> avant = service.etatActuel(d);
            d.getContenu().forEach((champ, valeur) -> {
                Object ancien = avant.get(champ);
                if (!Objects.equals(texte(ancien), texte(valeur))) {
                    changements.add(new Changement(champ, ancien, valeur));
                }
            });
        }
        return new DemandeVue(d.getId(), a.getId(), a.getNomComplet(), a.getMatricule(), d.getNature(), d.getMotif(),
                d.getStatut(), nom(d.getDemandeePar()), d.getDemandeeLe(), nom(d.getDecideePar()), d.getDecideeLe(),
                d.getMotifRefus(), changements);
    }

    /** « 12 » et 12, ou « » et null, ne sont pas un changement. */
    private static String texte(Object v) {
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null
                : utilisateurs.findById(utilisateurId).map(Utilisateur::getNomComplet).orElse(null);
    }
}
