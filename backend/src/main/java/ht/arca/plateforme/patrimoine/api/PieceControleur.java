package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.domaine.PieceMaintenance;
import ht.arca.plateforme.patrimoine.service.PieceMaintenanceService;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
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

/**
 * Pièces de rechange des maintenances (INF-06) : le gestionnaire du bien les demande, le gestionnaire
 * de stock les sert (décision d'Orelus, 10 déc.).
 */
@RestController
@RequestMapping("/api/patrimoine")
public class PieceControleur {

    private static final String MAGASINIER = "hasAuthority('STOCK_GERER')";

    private final PieceMaintenanceService service;
    private final ArticleDepot articles;

    public PieceControleur(PieceMaintenanceService service, ArticleDepot articles) {
        this.service = service;
        this.articles = articles;
    }

    /** Articles actifs du catalogue du Stock, pour choisir une pièce. */
    @GetMapping("/articles")
    @PreAuthorize(ParametresPatrimoineControleur.GERER)
    public List<ArticleChoix> articles(@RequestParam(required = false) String q) {
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toUpperCase() + "%";
        return articles.rechercher(motif, null, true, PageRequest.of(0, 30)).stream()
                .map(a -> new ArticleChoix(a.getId(), a.getCode(), a.getLibelle(), a.getUnite())).toList();
    }

    @GetMapping("/maintenances/{id}/pieces")
    @PreAuthorize(ParametresPatrimoineControleur.LIRE)
    public List<PieceVue> pieces(@PathVariable Long id) {
        return service.deLaMaintenance(id).stream().map(PieceControleur::vue).toList();
    }

    @PostMapping("/maintenances/{id}/pieces")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(ParametresPatrimoineControleur.GERER)
    public PieceVue demander(@PathVariable Long id, @RequestBody SaisiePiece s) {
        service.demander(id, s.articleId(), s.quantite());
        return service.deLaMaintenance(id).stream().reduce((a, b) -> b).map(PieceControleur::vue).orElseThrow();
    }

    @GetMapping("/pieces-a-servir")
    @PreAuthorize(MAGASINIER)
    public List<PieceVue> aServir() {
        return service.aServir().stream().map(PieceControleur::vue).toList();
    }

    @PostMapping("/pieces/{id}/service")
    @PreAuthorize(MAGASINIER)
    public PieceVue servir(@PathVariable Long id, @RequestBody Service s) {
        PieceMaintenance p = service.servir(id, s.quantite());
        return new PieceVue(p.getId(), p.getMaintenanceId(), null, null, null, p.getArticleId(), null, null,
                p.getQuantite(), p.getQuantiteServie(), p.getStatut(), p.getMotifRefus(), p.getTraiteeLe());
    }

    @PostMapping("/pieces/{id}/refus")
    @PreAuthorize(MAGASINIER)
    public PieceVue refuser(@PathVariable Long id, @RequestBody Refus s) {
        PieceMaintenance p = service.refuser(id, s.texte());
        return new PieceVue(p.getId(), p.getMaintenanceId(), null, null, null, p.getArticleId(), null, null,
                p.getQuantite(), p.getQuantiteServie(), p.getStatut(), p.getMotifRefus(), p.getTraiteeLe());
    }

    private static PieceVue vue(PieceMaintenanceService.Ligne l) {
        PieceMaintenance p = l.piece();
        return new PieceVue(p.getId(), p.getMaintenanceId(), l.bien().getId(), l.bien().getNumeroInventaire(),
                l.bien().getLibelle(), l.article().getId(), l.article().getLibelle(), l.article().getUnite(),
                p.getQuantite(), p.getQuantiteServie(), p.getStatut(), p.getMotifRefus(), p.getTraiteeLe());
    }

    public record SaisiePiece(Long articleId, Integer quantite) {
    }

    public record Service(Integer quantite) {
    }

    public record Refus(String texte) {
    }

    public record ArticleChoix(Long id, String code, String libelle, String unite) {
    }

    public record PieceVue(Long id, Long maintenanceId, Long bienId, String numeroInventaire, String bien,
                           Long articleId, String article, String unite, int quantite, int quantiteServie,
                           String statut, String motifRefus, Instant traiteeLe) {
    }
}
