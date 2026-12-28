package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.socle.api.ReponseFacture;
import ht.arca.plateforme.socle.api.ReponseFacture.FactureVue;
import ht.arca.plateforme.stock.depot.EtatStockRequetes;
import ht.arca.plateforme.stock.domaine.Entree;
import ht.arca.plateforme.stock.domaine.Mouvement;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import ht.arca.plateforme.stock.service.EntreeService;
import ht.arca.plateforme.stock.service.EtatStockService;
import ht.arca.plateforme.stock.service.FactureEntreeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** État du stock, mouvements et entrées d'un magasin (STK-02, STK-04). */
@RestController
@RequestMapping("/api/stock")
public class StockControleur {

    private static final String CONSULTER = "hasAnyAuthority('STOCK_GERER', 'STOCK_CONSULTER')";

    private final EtatStockService etat;
    private final EntreeService entrees;
    private final FactureEntreeService factures;
    private final ZoneId fuseau;

    public StockControleur(EtatStockService etat, EntreeService entrees, FactureEntreeService factures,
                           @Value("${arca.fuseau-affichage}") String fuseau) {
        this.etat = etat;
        this.entrees = entrees;
        this.factures = factures;
        this.fuseau = ZoneId.of(fuseau);
    }

    @GetMapping("/magasins/{id}/etat")
    @PreAuthorize(CONSULTER)
    public List<LigneEtatVue> etat(@PathVariable Long id, @RequestParam(required = false) String q,
                                   @RequestParam(required = false) Long categorieId,
                                   @RequestParam(defaultValue = "false") boolean sousSeuil) {
        return etat.etat(id, q, categorieId, sousSeuil).stream().map(LigneEtatVue::de).toList();
    }

    /** Mouvements d'un magasin ; les dates sont prises à l'heure d'Haïti, le dernier jour compris. */
    @GetMapping("/magasins/{id}/mouvements")
    @PreAuthorize(CONSULTER)
    public PageVue<MouvementVue> mouvements(@PathVariable Long id, @RequestParam(required = false) Long articleId,
                                            @RequestParam(required = false) TypeMouvement type,
                                            @RequestParam(required = false) LocalDate du,
                                            @RequestParam(required = false) LocalDate au,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "50") int taille) {
        Instant debut = du == null ? null : du.atStartOfDay(fuseau).toInstant();
        Instant fin = au == null ? null : au.plusDays(1).atStartOfDay(fuseau).toInstant();
        return PageVue.de(etat.mouvements(id, articleId, type, debut, fin, PageVue.requete(page, taille, Sort.unsorted())),
                MouvementVue::de);
    }

    /** Livraisons du magasin, avec le nombre de factures de chacune. */
    @GetMapping("/magasins/{id}/entrees")
    @PreAuthorize(CONSULTER)
    public PageVue<EntreeVue> entrees(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean sansFacture,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "25") int taille) {
        Page<Entree> livraisons = entrees.lister(id, sansFacture, PageVue.requete(page, taille, Sort.unsorted()));
        var nombres = factures.compter(livraisons.map(Entree::getId).getContent());
        return PageVue.de(livraisons, e -> EntreeVue.de(e, nombres.getOrDefault(e.getId(), 0L)));
    }

    @PostMapping("/magasins/{id}/entrees")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public EntreeDetailVue enregistrerEntree(@PathVariable Long id, @Valid @RequestBody SaisieEntree s) {
        return EntreeDetailVue.de(entrees.enregistrer(id, s.versService()), 0);
    }

    @GetMapping("/entrees/{id}")
    @PreAuthorize(CONSULTER)
    public EntreeDetailVue entree(@PathVariable Long id) {
        return EntreeDetailVue.de(entrees.consulter(id), factures.compter(List.of(id)).getOrDefault(id, 0L));
    }

    // Factures des livraisons -------------------------------------------------------------------

    @GetMapping("/entrees/{id}/factures")
    @PreAuthorize(CONSULTER)
    public List<FactureVue> factures(@PathVariable Long id) {
        return factures.lister(id).stream().map(f -> FactureVue.de(f, factures.retirable(f))).toList();
    }

    @PostMapping(path = "/entrees/{id}/factures", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public FactureVue joindreFacture(@PathVariable Long id, @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FactureVue.de(factures.joindre(id, fichier.getOriginalFilename(), fichier.getContentType(), in), true);
        }
    }

    @GetMapping("/entrees/{id}/factures/{factureId}")
    @PreAuthorize(CONSULTER)
    public ResponseEntity<Resource> ouvrirFacture(@PathVariable Long id, @PathVariable Long factureId) {
        FactureEntreeService.Fichier f = factures.ouvrir(id, factureId);
        return ReponseFacture.de(f.infos(), f.contenu());
    }

    @DeleteMapping("/entrees/{id}/factures/{factureId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public void retirerFacture(@PathVariable Long id, @PathVariable Long factureId) {
        factures.retirer(id, factureId);
    }

    public record SaisieLigneEntree(
            @NotNull(message = "L'article est obligatoire.") Long articleId,
            @NotNull(message = "La quantité est obligatoire.") @Positive(message = "La quantité doit être positive.") Integer quantite,
            @PositiveOrZero(message = "Le prix ne peut pas être négatif.") BigDecimal prixUnitaire) {
    }

    public record SaisieEntree(
            @NotBlank(message = "Le fournisseur est obligatoire.") @Size(max = 200, message = "200 caractères au plus.") String fournisseur,
            @Size(max = 50, message = "50 caractères au plus.") String numeroBonLivraison,
            @NotNull(message = "La date de réception est obligatoire.") LocalDate dateReception,
            @Size(max = 500, message = "500 caractères au plus.") String observations,
            @NotEmpty(message = "Ajoutez au moins un article.") List<@Valid SaisieLigneEntree> lignes) {
        EntreeService.Saisie versService() {
            return new EntreeService.Saisie(fournisseur, numeroBonLivraison, dateReception, observations,
                    lignes.stream().map(l -> new EntreeService.Ligne(l.articleId(), l.quantite(), l.prixUnitaire())).toList());
        }
    }

    public record LigneEtatVue(Long articleId, String code, String libelle, String categorie, String unite,
                               int seuilAlerte, int quantite, boolean sousSeuil) {
        static LigneEtatVue de(EtatStockRequetes.Ligne l) {
            return new LigneEtatVue(l.articleId(), l.code(), l.libelle(), l.categorie(), l.unite(), l.seuilAlerte(),
                    l.quantite(), l.sousSeuil());
        }
    }

    public record MouvementVue(Long id, Instant date, TypeMouvement type, Long articleId, String articleCode,
                               String articleLibelle, String unite, int quantite, int quantiteApres,
                               BigDecimal prixUnitaire, Long entreeId, Long directionBeneficiaireId, String motif,
                               Long auteurId) {
        static MouvementVue de(Mouvement m) {
            return new MouvementVue(m.getId(), m.getDateMouvement(), m.getType(), m.getArticle().getId(),
                    m.getArticle().getCode(), m.getArticle().getLibelle(), m.getArticle().getUnite(), m.getQuantite(),
                    m.getQuantiteApres(), m.getPrixUnitaire(), m.getEntreeId(), m.getDirectionBeneficiaireId(),
                    m.getMotif(), m.getCreePar());
        }
    }

    public record EntreeVue(Long id, Long magasinId, String fournisseur, String numeroBonLivraison,
                            LocalDate dateReception, String observations, Instant creeLe, long factures) {
        static EntreeVue de(Entree e, long factures) {
            return new EntreeVue(e.getId(), e.getMagasin().getId(), e.getFournisseur(), e.getNumeroBonLivraison(),
                    e.getDateReception(), e.getObservations(), e.getCreeLe(), factures);
        }
    }

    public record EntreeDetailVue(EntreeVue entree, List<MouvementVue> lignes) {
        static EntreeDetailVue de(EntreeService.EntreeDetaillee d, long factures) {
            return new EntreeDetailVue(EntreeVue.de(d.entree(), factures), d.lignes().stream().map(MouvementVue::de).toList());
        }
    }
}
