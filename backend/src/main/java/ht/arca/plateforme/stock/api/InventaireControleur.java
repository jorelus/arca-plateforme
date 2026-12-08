package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.stock.domaine.Inventaire;
import ht.arca.plateforme.stock.domaine.LigneInventaire;
import ht.arca.plateforme.stock.domaine.NatureInventaire;
import ht.arca.plateforme.stock.domaine.StatutInventaire;
import ht.arca.plateforme.stock.service.InventaireService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Instant;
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
import org.springframework.web.multipart.MultipartFile;

/** Inventaires et reprise de l'inventaire initial (STK-05, STK-06). */
@RestController
@RequestMapping("/api/stock")
public class InventaireControleur {

    private final InventaireService service;

    public InventaireControleur(InventaireService service) {
        this.service = service;
    }

    @GetMapping("/magasins/{id}/inventaires")
    @PreAuthorize("hasAnyAuthority('STOCK_GERER', 'STOCK_CONSULTER')")
    public List<InventaireResume> lister(@PathVariable Long id) {
        return service.lister(id).stream().map(InventaireResume::de).toList();
    }

    @PostMapping("/magasins/{id}/inventaires")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public InventaireDetail ouvrir(@PathVariable Long id, @Valid @RequestBody SaisieOuverture s) {
        return InventaireDetail.de(service.ouvrir(id, s.nature(), s.observations()));
    }

    @GetMapping("/inventaires/{id}")
    @PreAuthorize("hasAnyAuthority('STOCK_GERER', 'STOCK_CONSULTER')")
    public InventaireDetail consulter(@PathVariable Long id) {
        return InventaireDetail.de(service.consulter(id));
    }

    @PutMapping("/inventaires/{id}/comptages")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public InventaireDetail compter(@PathVariable Long id, @Valid @RequestBody List<@Valid SaisieComptage> comptages) {
        return InventaireDetail.de(service.compter(id, comptages.stream()
                .map(c -> new InventaireService.Comptage(c.articleId(), null, c.quantiteComptee(), c.justification()))
                .toList()));
    }

    @PostMapping(path = "/inventaires/{id}/import", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public InventaireDetail importer(@PathVariable Long id, @RequestParam("fichier") MultipartFile fichier)
            throws IOException {
        return InventaireDetail.de(service.importer(id, fichier.getBytes()));
    }

    @PostMapping("/inventaires/{id}/validation")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public InventaireDetail valider(@PathVariable Long id) {
        return InventaireDetail.de(service.valider(id));
    }

    @PostMapping("/inventaires/{id}/abandon")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public InventaireDetail abandonner(@PathVariable Long id, @RequestBody DemandeControleur.Commentaire c) {
        return InventaireDetail.de(service.abandonner(id, c.texte()));
    }

    public record SaisieOuverture(NatureInventaire nature,
                                  @Size(max = 500, message = "500 caractères au plus.") String observations) {
    }

    public record SaisieComptage(@NotNull Long articleId,
                                 @PositiveOrZero(message = "La quantité comptée ne peut pas être négative.") Integer quantiteComptee,
                                 @Size(max = 500, message = "500 caractères au plus.") String justification) {
    }

    public record InventaireResume(Long id, Long magasinId, NatureInventaire nature, StatutInventaire statut,
                                   Instant ouvertLe, Long ouvertPar, Instant closLe, Long closPar,
                                   String observations, String motifAbandon) {
        static InventaireResume de(Inventaire i) {
            return new InventaireResume(i.getId(), i.getMagasin().getId(), i.getNature(), i.getStatut(), i.getOuvertLe(),
                    i.getOuvertPar(), i.getClosLe(), i.getClosPar(), i.getObservations(), i.getMotifAbandon());
        }
    }

    public record LigneVue(Long articleId, String code, String libelle, String unite, int quantiteTheorique,
                           Integer quantiteComptee, int ecart, String justification) {
        static LigneVue de(LigneInventaire l) {
            return new LigneVue(l.getArticle().getId(), l.getArticle().getCode(), l.getArticle().getLibelle(),
                    l.getArticle().getUnite(), l.getQuantiteTheorique(), l.getQuantiteComptee(), l.getEcart(),
                    l.getJustification());
        }
    }

    public record InventaireDetail(InventaireResume inventaire, List<LigneVue> lignes, long comptees, long ecarts) {
        static InventaireDetail de(Inventaire i) {
            List<LigneVue> lignes = i.getLignes().stream().map(LigneVue::de).toList();
            return new InventaireDetail(InventaireResume.de(i), lignes,
                    lignes.stream().filter(l -> l.quantiteComptee() != null).count(),
                    lignes.stream().filter(l -> l.ecart() != 0).count());
        }
    }
}
