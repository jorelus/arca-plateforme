package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.CategorieArticle;
import ht.arca.plateforme.stock.service.CatalogueService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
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

/** Catalogue des articles et catégories (STK-01). */
@RestController
@RequestMapping("/api/stock")
public class CatalogueControleur {

    private static final String LIRE = "hasAnyAuthority('STOCK_CATALOGUE_LIRE', 'STOCK_ARTICLE_GERER', 'STOCK_GERER')";

    private final CatalogueService service;

    public CatalogueControleur(CatalogueService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    @PreAuthorize(LIRE)
    public List<CategorieVue> categories() {
        return service.categories().stream().map(CategorieVue::de).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_ARTICLE_GERER')")
    public CategorieVue creerCategorie(@Valid @RequestBody SaisieCategorie s) {
        return CategorieVue.de(service.creerCategorie(s.versService()));
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('STOCK_ARTICLE_GERER')")
    public CategorieVue modifierCategorie(@PathVariable Long id, @Valid @RequestBody SaisieCategorie s) {
        return CategorieVue.de(service.modifierCategorie(id, s.versService(), s.version()));
    }

    /** Recherche d'articles, page par page, triée par libellé. */
    @GetMapping("/articles")
    @PreAuthorize(LIRE)
    public PageVue<ArticleVue> articles(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) Long categorieId,
                                        @RequestParam(required = false) Boolean actif,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int taille) {
        return PageVue.de(service.rechercher(q, categorieId, actif, PageVue.requete(page, taille, Sort.by("libelle"))),
                ArticleVue::de);
    }

    @GetMapping("/articles/{id}")
    @PreAuthorize(LIRE)
    public ArticleVue article(@PathVariable Long id) {
        return ArticleVue.de(service.consulter(id));
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_ARTICLE_GERER')")
    public ArticleVue creerArticle(@Valid @RequestBody SaisieArticle s) {
        return ArticleVue.de(service.creerArticle(s.versService()));
    }

    @PutMapping("/articles/{id}")
    @PreAuthorize("hasAuthority('STOCK_ARTICLE_GERER')")
    public ArticleVue modifierArticle(@PathVariable Long id, @Valid @RequestBody SaisieArticle s) {
        return ArticleVue.de(service.modifierArticle(id, s.versService(), s.version()));
    }

    /** Reprise du catalogue depuis un fichier CSV (STK-06). */
    @PostMapping(path = "/articles/import", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('STOCK_ARTICLE_GERER')")
    public java.util.Map<String, Integer> importer(@org.springframework.web.bind.annotation.RequestParam("fichier")
                                                   org.springframework.web.multipart.MultipartFile fichier)
            throws java.io.IOException {
        return java.util.Map.of("crees", service.importerArticles(fichier.getBytes()));
    }

    public record SaisieCategorie(
            @NotBlank(message = "Le code est obligatoire.") String code,
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 100, message = "100 caractères au plus.") String libelle,
            Boolean actif,
            Integer version) {
        CatalogueService.SaisieCategorie versService() {
            return new CatalogueService.SaisieCategorie(code, libelle, actif);
        }
    }

    public record SaisieArticle(
            @NotBlank(message = "Le code est obligatoire.") String code,
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 200, message = "200 caractères au plus.") String libelle,
            @Size(max = 500, message = "500 caractères au plus.") String description,
            @NotNull(message = "La catégorie est obligatoire.") Long categorieId,
            @NotBlank(message = "L'unité est obligatoire.") @Size(max = 30, message = "30 caractères au plus.") String unite,
            @PositiveOrZero(message = "Le seuil ne peut pas être négatif.") Integer seuilAlerte,
            Boolean actif,
            Boolean consigne,
            @PositiveOrZero(message = "La consigne ne peut pas être négative.") java.math.BigDecimal montantConsigne,
            Integer version) {
        CatalogueService.SaisieArticle versService() {
            return new CatalogueService.SaisieArticle(code, libelle, description, categorieId, unite, seuilAlerte, actif,
                    consigne, montantConsigne);
        }
    }

    public record CategorieVue(Long id, String code, String libelle, boolean actif, int version) {
        static CategorieVue de(CategorieArticle c) {
            return new CategorieVue(c.getId(), c.getCode(), c.getLibelle(), c.isActif(), c.getVersion());
        }
    }

    public record ArticleVue(Long id, String code, String libelle, String description, CategorieVue categorie,
                             String unite, int seuilAlerte, boolean actif, boolean consigne,
                             java.math.BigDecimal montantConsigne, int version) {
        static ArticleVue de(Article a) {
            return new ArticleVue(a.getId(), a.getCode(), a.getLibelle(), a.getDescription(),
                    CategorieVue.de(a.getCategorie()), a.getUnite(), a.getSeuilAlerte(), a.isActif(), a.isConsigne(),
                    a.getMontantConsigne(), a.getVersion());
        }
    }
}
