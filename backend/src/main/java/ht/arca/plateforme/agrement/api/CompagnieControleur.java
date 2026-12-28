package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.DecisionAgrement;
import ht.arca.plateforme.agrement.domaine.NatureDecision;
import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.agrement.service.CompagnieService;
import ht.arca.plateforme.agrement.service.PermissionsAgrement;
import ht.arca.plateforme.socle.service.CloisonnementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Registre des compagnies et décisions d'agrément (CER-03, D-26). */
@RestController
@RequestMapping("/api/agrement/compagnies")
public class CompagnieControleur {

    private static final String LIRE = "hasAnyAuthority('AGREMENT_REGISTRE_CONSULTER', 'AGREMENT_COMPAGNIE_GERER')";
    private static final String GERER = "hasAuthority('AGREMENT_COMPAGNIE_GERER')";

    private final CompagnieService service;
    private final CloisonnementService cloisonnement;
    private final List<ComplementFiche> complements;

    public CompagnieControleur(CompagnieService service, CloisonnementService cloisonnement,
                               List<ComplementFiche> complements) {
        this.service = service;
        this.cloisonnement = cloisonnement;
        this.complements = complements;
    }

    /** Recherche de compagnies, page par page, triée par raison sociale. */
    @GetMapping
    @PreAuthorize(LIRE)
    public PageVue<CompagnieVue> rechercher(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) Long typeId,
                                            @RequestParam(required = false) StatutCompagnie statut,
                                            @RequestParam(required = false) Boolean aControler,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "50") int taille) {
        return PageVue.de(service.rechercher(q, typeId, statut, aControler,
                PageVue.requete(page, taille, Sort.by("raisonSociale"))), CompagnieVue::de);
    }

    /** Fiche complète ; chaque ouverture est tracée (D-16). */
    @GetMapping("/{id}")
    @PreAuthorize(LIRE)
    public FicheVue fiche(@PathVariable Long id) {
        return fiche(service.consulter(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public FicheVue creer(@Valid @RequestBody SaisieCreation s) {
        return fiche(service.creer(s.compagnie().versService(), s.approbation().versService(NatureDecision.APPROBATION)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(GERER)
    public FicheVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieCompagnie s) {
        return fiche(service.modifier(id, s.versService(), s.version()));
    }

    @PostMapping("/{id}/decisions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public FicheVue decision(@PathVariable Long id, @Valid @RequestBody SaisieDecision s) {
        service.enregistrerDecision(id, s.versService(s.nature()));
        return fiche(service.geree(id));
    }

    @PostMapping("/{id}/controle")
    @PreAuthorize(GERER)
    public FicheVue controler(@PathVariable Long id, @RequestBody(required = false) SaisieVersion s) {
        return fiche(service.marquerControlee(id, s == null ? null : s.version()));
    }

    @PostMapping("/{id}/annulation")
    @PreAuthorize(GERER)
    public FicheVue annuler(@PathVariable Long id, @Valid @RequestBody SaisieMotif s) {
        return fiche(service.annulerFiche(id, s.motif(), s.version()));
    }

    /** La fiche complète : décisions, approbation en vigueur et actions permises à l'agent connecté. */
    private FicheVue fiche(Compagnie c) {
        List<String> actions = new ArrayList<>();
        if (cloisonnement.perimetre(PermissionsAgrement.COMPAGNIE_GERER).couvre(c.getDirectionId())
                && c.getStatut() != StatutCompagnie.ANNULEE) {
            actions.add("MODIFIER");
            actions.add("DECISION");
            actions.add("ANNULER_FICHE");
            if (!c.isFicheControlee()) {
                actions.add("CONTROLER");
            }
        }
        FicheVue v = new FicheVue(CompagnieVue.de(c),
                service.decisions(c.getId()).stream().map(DecisionVue::de).toList(),
                service.approbationEnVigueur(c.getId()).map(DecisionVue::de).orElse(null),
                actions, new java.util.LinkedHashMap<>());
        complements.forEach(x -> x.completer(c, v));
        return v;
    }

    /** Ajoute à la fiche ce que d'autres parties du module savent (certificats…). */
    public interface ComplementFiche {
        void completer(Compagnie c, FicheVue fiche);
    }

    public record SaisieCompagnie(
            @NotBlank(message = "La raison sociale est obligatoire.") @Size(max = 200, message = "200 caractères au plus.") String raisonSociale,
            @Size(max = 30, message = "30 caractères au plus.") String sigle,
            @NotNull(message = "Le type de compagnie est obligatoire.") Long typeId,
            @Size(max = 50, message = "50 caractères au plus.") String identifiantLegal,
            @Size(max = 300, message = "300 caractères au plus.") String adresse,
            @Size(max = 50, message = "50 caractères au plus.") String telephone,
            @Size(max = 150, message = "150 caractères au plus.") String courriel,
            @Size(max = 150, message = "150 caractères au plus.") String representant,
            Long directionId,
            Integer version) {
        CompagnieService.Saisie versService() {
            return new CompagnieService.Saisie(raisonSociale, sigle, typeId, identifiantLegal, adresse, telephone,
                    courriel, representant, directionId);
        }
    }

    public record SaisieDecision(
            NatureDecision nature,
            @NotBlank(message = "La référence de la décision est obligatoire.") @Size(max = 100, message = "100 caractères au plus.") String reference,
            @NotNull(message = "La date de la décision est obligatoire.") LocalDate dateDecision,
            @Size(max = 500, message = "500 caractères au plus.") String observations) {
        CompagnieService.SaisieDecision versService(NatureDecision n) {
            return new CompagnieService.SaisieDecision(n, reference, dateDecision, observations);
        }
    }

    public record SaisieCreation(@NotNull @Valid SaisieCompagnie compagnie,
                                 @NotNull(message = "La décision d'approbation est obligatoire.") @Valid SaisieDecision approbation) {
    }

    public record SaisieVersion(Integer version) {
    }

    public record SaisieMotif(@NotBlank(message = "Le motif est obligatoire.") @Size(max = 500, message = "500 caractères au plus.") String motif,
                              Integer version) {
    }

    public record CompagnieVue(Long id, String raisonSociale, String nomNormalise, String sigle, Long typeId,
                               String typeLibelle, String identifiantLegal, String adresse, String telephone,
                               String courriel, String representant, String sysadecId, StatutCompagnie statut,
                               boolean ficheControlee, String motifAnnulation, Long directionId, Instant creeLe,
                               int version) {
        static CompagnieVue de(Compagnie c) {
            return new CompagnieVue(c.getId(), c.getRaisonSociale(), c.getNomNormalise(), c.getSigle(),
                    c.getType().getId(), c.getType().getLibelle(), c.getIdentifiantLegal(), c.getAdresse(),
                    c.getTelephone(), c.getCourriel(), c.getRepresentant(), c.getSysadecId(), c.getStatut(),
                    c.isFicheControlee(), c.getMotifAnnulation(), c.getDirectionId(), c.getCreeLe(), c.getVersion());
        }
    }

    public record DecisionVue(Long id, NatureDecision nature, String reference, LocalDate dateDecision,
                              String observations, Instant creeLe) {
        static DecisionVue de(DecisionAgrement d) {
            return new DecisionVue(d.getId(), d.getNature(), d.getReference(), d.getDateDecision(), d.getObservations(),
                    d.getCreeLe());
        }
    }

    /**
     * Fiche d'une compagnie : identité, décisions, approbation en vigueur, actions possibles pour
     * l'agent connecté (le serveur revérifie toujours) et compléments (certificats…).
     */
    public record FicheVue(CompagnieVue compagnie, List<DecisionVue> decisions, DecisionVue approbationEnVigueur,
                           List<String> actions, java.util.Map<String, Object> complements) {
    }
}
