package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.domaine.AttributionLicence;
import ht.arca.plateforme.patrimoine.domaine.Licence;
import ht.arca.plateforme.patrimoine.domaine.Logiciel;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import ht.arca.plateforme.patrimoine.domaine.TypeLicence;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.service.Beneficiaires;
import ht.arca.plateforme.patrimoine.service.EcheanceService;
import ht.arca.plateforme.patrimoine.service.FacturePatrimoineService;
import ht.arca.plateforme.patrimoine.service.LicenceService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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

/** Logiciels et licences (INF-03, RG-23) ; échéances des garanties et des licences (INF-04). */
@RestController
@RequestMapping("/api/patrimoine")
public class LicenceControleur {

    private static final String INFO = "hasAuthority('PATRIMOINE_INFORMATIQUE_GERER')";
    private static final String LIRE = "hasAnyAuthority('PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_CONSULTER')";

    private final LicenceService service;
    private final EcheanceService echeances;
    private final BienDepot biens;
    private final Beneficiaires beneficiaires;
    private final FacturePatrimoineService factures;

    public LicenceControleur(LicenceService service, EcheanceService echeances, BienDepot biens,
                             Beneficiaires beneficiaires, FacturePatrimoineService factures) {
        this.service = service;
        this.echeances = echeances;
        this.biens = biens;
        this.beneficiaires = beneficiaires;
        this.factures = factures;
    }

    @GetMapping("/logiciels")
    @PreAuthorize(LIRE)
    public List<LogicielVue> logiciels() {
        return service.logiciels().stream().map(LogicielVue::de).toList();
    }

    @PostMapping("/logiciels")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(INFO)
    public LogicielVue creerLogiciel(@RequestBody SaisieLogiciel s) {
        return LogicielVue.de(service.creerLogiciel(new LicenceService.SaisieLogiciel(s.nom(), s.editeur(), s.description(), s.actif())));
    }

    @PutMapping("/logiciels/{id}")
    @PreAuthorize(INFO)
    public LogicielVue modifierLogiciel(@PathVariable Long id, @RequestBody SaisieLogiciel s) {
        return LogicielVue.de(service.modifierLogiciel(id,
                new LicenceService.SaisieLogiciel(s.nom(), s.editeur(), s.description(), s.actif()), s.version()));
    }

    /** Licences visibles, avec leurs postes pris et le nombre de factures jointes. */
    @GetMapping("/licences")
    @PreAuthorize(LIRE)
    public List<LicenceVue> licences() {
        List<LicenceService.EtatLicence> etats = service.licences();
        var nombres = factures.compter(ObjetFacture.LICENCE, etats.stream().map(e -> e.licence().getId()).toList());
        // La page des licences montre les postes pris de chacune : on les envoie avec la liste.
        return etats.stream().map(e -> {
            Long id = e.licence().getId();
            return LicenceVue.de(e, service.postes(id).stream().map(this::vue).toList(), nombres.getOrDefault(id, 0L));
        }).toList();
    }

    @GetMapping("/licences/{id}")
    @PreAuthorize(LIRE)
    public LicenceVue licence(@PathVariable Long id) {
        return LicenceVue.de(service.consulter(id), service.postes(id).stream().map(this::vue).toList(),
                factures.compter(ObjetFacture.LICENCE, List.of(id)).getOrDefault(id, 0L));
    }

    @PostMapping("/licences")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(INFO)
    public LicenceVue creer(@RequestBody SaisieLicence s) {
        Licence l = service.creer(s.versService());
        return licence(l.getId());
    }

    @PutMapping("/licences/{id}")
    @PreAuthorize(INFO)
    public LicenceVue modifier(@PathVariable Long id, @RequestBody SaisieLicence s) {
        service.modifier(id, s.versService(), s.version());
        return licence(id);
    }

    @PostMapping("/licences/{id}/postes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(INFO)
    public PosteVue attribuer(@PathVariable Long id, @RequestBody SaisiePoste s) {
        return vue(service.attribuer(id, s.bienId(), s.agentId()));
    }

    @PostMapping("/postes-licence/{id}/liberation")
    @PreAuthorize(INFO)
    public PosteVue liberer(@PathVariable Long id) {
        return vue(service.liberer(id));
    }

    /** Garanties et licences qui arrivent à échéance dans les {@code jours} jours, ou déjà échues. */
    @GetMapping("/echeances")
    @PreAuthorize(ParametresPatrimoineControleur.LIRE)
    public List<EcheanceService.Echeance> echeances(@RequestParam(required = false) Integer jours) {
        return echeances.lister(jours);
    }

    /** Un poste de licence, avec son titulaire : un ordinateur ou un agent. */
    private PosteVue vue(AttributionLicence a) {
        String titulaire;
        if (a.getBienId() != null) {
            titulaire = biens.findById(a.getBienId()).map(b -> b.getNumeroInventaire() + " · " + b.getLibelle()).orElse("Poste");
        } else {
            titulaire = beneficiaires.agent(a.getAgentId());
        }
        return new PosteVue(a.getId(), a.getBienId(), a.getAgentId(), titulaire, a.getDateDebut(), a.getDateFin());
    }

    public record SaisieLogiciel(String nom, String editeur, String description, Boolean actif, Integer version) {
    }

    public record SaisieLicence(Long logicielId, String reference, TypeLicence type, Integer postes, LocalDate dateAchat,
                                LocalDate dateExpiration, String fournisseur, BigDecimal cout, Long directionId,
                                String observations, Boolean active, Integer version) {
        LicenceService.SaisieLicence versService() {
            return new LicenceService.SaisieLicence(logicielId, reference, type, postes, dateAchat, dateExpiration,
                    fournisseur, cout, directionId, observations, active);
        }
    }

    public record SaisiePoste(Long bienId, Long agentId) {
    }

    public record LogicielVue(Long id, String nom, String editeur, String description, boolean actif, int version) {
        static LogicielVue de(Logiciel l) {
            return new LogicielVue(l.getId(), l.getNom(), l.getEditeur(), l.getDescription(), l.isActif(), l.getVersion());
        }
    }

    public record PosteVue(Long id, Long bienId, Long agentId, String titulaire, LocalDate dateDebut, LocalDate dateFin) {
    }

    public record LicenceVue(Long id, Long logicielId, String logiciel, String reference, TypeLicence type, int postes,
                             long postesUtilises, LocalDate dateAchat, LocalDate dateExpiration, String fournisseur,
                             BigDecimal cout, Long directionId, String observations, boolean active,
                             List<PosteVue> postesPris, long factures, int version) {
        static LicenceVue de(LicenceService.EtatLicence e, List<PosteVue> pris, long factures) {
            Licence l = e.licence();
            return new LicenceVue(l.getId(), l.getLogiciel().getId(), l.getLogiciel().getNom(), l.getReference(),
                    l.getType(), l.getPostes(), e.postesUtilises(), l.getDateAchat(), l.getDateExpiration(),
                    l.getFournisseur(), l.getCout(), l.getDirectionId(), l.getObservations(), l.isActive(), pris,
                    factures, l.getVersion());
        }
    }
}
