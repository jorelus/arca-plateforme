package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.stock.domaine.Periodicite;
import ht.arca.plateforme.stock.domaine.RetourConsigne;
import ht.arca.plateforme.stock.service.ConsigneService;
import ht.arca.plateforme.stock.service.DotationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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

/** Eau : dotations régulières par service (D-50) et gallons consignés (D-47, STK-08). */
@RestController
@RequestMapping("/api/stock")
public class EauControleur {

    private static final String CONSULTER = "hasAnyAuthority('STOCK_GERER', 'STOCK_CONSULTER')";
    private static final String GERER = "hasAuthority('STOCK_GERER')";

    private final DotationService dotations;
    private final ConsigneService consignes;
    private final DirectionDepot directions;

    public EauControleur(DotationService dotations, ConsigneService consignes, DirectionDepot directions) {
        this.dotations = dotations;
        this.consignes = consignes;
        this.directions = directions;
    }

    /** Entités actives de l'organigramme (DG, directions, unités, services, sections), à qui une dotation peut être attribuée. */
    @GetMapping("/beneficiaires")
    @PreAuthorize(GERER)
    public List<BeneficiaireVue> beneficiaires() {
        return directions.findAll().stream().filter(Direction::isActif)
                .filter(d -> d.getType().accueilleDesComptes())  // pas le Conseil d'administration (D-55)
                .sorted(java.util.Comparator.comparing(Direction::getLibelle))
                .map(d -> new BeneficiaireVue(d.getId(), d.getLibelle(), d.getType())).toList();
    }

    public record BeneficiaireVue(Long id, String libelle, TypeDirection type) {
    }

    // Dotations ---------------------------------------------------------------------------------

    @GetMapping("/magasins/{id}/dotations")
    @PreAuthorize(CONSULTER)
    public List<DotationVue> dotations(@PathVariable Long id) {
        return dotations.lister(id).stream().map(DotationVue::de).toList();
    }

    @PostMapping("/magasins/{id}/dotations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public DotationVue creerDotation(@PathVariable Long id, @Valid @RequestBody SaisieDotation s) {
        return DotationVue.de(dotations.creer(id, s.versService()));
    }

    @PutMapping("/dotations/{id}")
    @PreAuthorize(GERER)
    public DotationVue modifierDotation(@PathVariable Long id, @Valid @RequestBody SaisieDotation s) {
        return DotationVue.de(dotations.modifier(id, s.versService(), s.version()));
    }

    @PostMapping("/dotations/{id}/distribution")
    @PreAuthorize(GERER)
    public DotationVue distribuer(@PathVariable Long id, @RequestBody(required = false) SaisieDistribution s) {
        return DotationVue.de(dotations.distribuer(id, s == null ? null : s.quantite(), s == null ? null : s.observations()));
    }

    @PostMapping("/magasins/{id}/dotations/distribution")
    @PreAuthorize(GERER)
    public List<DotationService.Bilan> distribuerTout(@PathVariable Long id) {
        return dotations.distribuerTout(id);
    }

    // Consignes ---------------------------------------------------------------------------------

    @GetMapping("/magasins/{id}/consignes")
    @PreAuthorize(CONSULTER)
    public List<ConsigneVue> consignes(@PathVariable Long id) {
        return consignes.etat(id).stream().map(ConsigneVue::de).toList();
    }

    @GetMapping("/magasins/{id}/consignes/retours")
    @PreAuthorize(CONSULTER)
    public PageVue<RetourVue> retours(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "25") int taille) {
        return PageVue.de(consignes.retours(id, PageVue.requete(page, taille, Sort.unsorted())), RetourVue::de);
    }

    @PostMapping("/magasins/{id}/consignes/retours")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public RetourVue rendre(@PathVariable Long id, @Valid @RequestBody SaisieRetour s) {
        return RetourVue.de(consignes.rendre(id, new ConsigneService.SaisieRetour(s.articleId(), s.quantite(),
                s.fournisseur(), s.reference(), s.dateRetour(), s.observations())));
    }

    // Formats -----------------------------------------------------------------------------------

    public record SaisieDotation(
            Long directionId,
            Long articleId,
            @NotNull(message = "La quantité est obligatoire.") @Positive(message = "La quantité doit être positive.") Integer quantite,
            @NotNull(message = "La périodicité est obligatoire.") Periodicite periodicite,
            Boolean actif,
            Integer version) {
        DotationService.Saisie versService() {
            return new DotationService.Saisie(directionId, articleId, quantite, periodicite, actif);
        }
    }

    public record SaisieDistribution(Integer quantite, @Size(max = 500, message = "500 caractères au plus.") String observations) {
    }

    public record SaisieRetour(
            @NotNull(message = "L'article est obligatoire.") Long articleId,
            @NotNull(message = "La quantité est obligatoire.") @Positive(message = "La quantité doit être positive.") Integer quantite,
            @NotBlank(message = "Le fournisseur est obligatoire.") @Size(max = 200, message = "200 caractères au plus.") String fournisseur,
            @Size(max = 50, message = "50 caractères au plus.") String reference,
            @NotNull(message = "La date du retour est obligatoire.") LocalDate dateRetour,
            @Size(max = 500, message = "500 caractères au plus.") String observations) {
    }

    public record DotationVue(Long id, Long magasinId, Long directionId, String direction, Long articleId,
                              String articleCode, String articleLibelle, String unite, int quantite,
                              Periodicite periodicite, boolean actif, int version, String periode,
                              Long distributionId, Integer quantiteRemise, int enStock) {
        static DotationVue de(DotationService.Situation s) {
            var d = s.dotation();
            return new DotationVue(d.getId(), d.getMagasin().getId(), d.getDirectionId(), s.direction(),
                    d.getArticle().getId(), d.getArticle().getCode(), d.getArticle().getLibelle(),
                    d.getArticle().getUnite(), d.getQuantite(), d.getPeriodicite(), d.isActif(), d.getVersion(),
                    s.periode(), s.distribution() == null ? null : s.distribution().getId(),
                    s.distribution() == null ? null : s.distribution().getQuantite(), s.enStock());
        }
    }

    public record ConsigneVue(Long articleId, String code, String libelle, String unite, BigDecimal montantConsigne,
                              int recus, int rendus, int detenus, int pleinsEnStock, int videsARendre,
                              BigDecimal consigneDetenue) {
        static ConsigneVue de(ConsigneService.Etat e) {
            return new ConsigneVue(e.articleId(), e.code(), e.libelle(), e.unite(), e.montantConsigne(), e.recus(),
                    e.rendus(), e.detenus(), e.pleinsEnStock(), e.videsARendre(), e.consigneDetenue());
        }
    }

    public record RetourVue(Long id, Long articleId, String articleLibelle, String unite, int quantite,
                            String fournisseur, String reference, LocalDate dateRetour, String observations) {
        static RetourVue de(RetourConsigne r) {
            return new RetourVue(r.getId(), r.getArticle().getId(), r.getArticle().getLibelle(),
                    r.getArticle().getUnite(), r.getQuantite(), r.getFournisseur(), r.getReference(),
                    r.getDateRetour(), r.getObservations());
        }
    }
}
