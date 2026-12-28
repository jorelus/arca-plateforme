package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AchatsRequetes;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import ht.arca.plateforme.patrimoine.service.FacturePatrimoineService;
import ht.arca.plateforme.socle.api.ReponseFacture;
import ht.arca.plateforme.socle.api.ReponseFacture.FactureVue;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Factures des biens, des licences et des maintenances ; liste des achats et réparations. */
@RestController
@RequestMapping("/api/patrimoine")
public class FacturePatrimoineControleur {

    private static final String GERER = ParametresPatrimoineControleur.GERER;
    private static final String LIRE = ParametresPatrimoineControleur.LIRE;
    private static final String FACTURES = "/{objet:biens|licences|maintenances}/{id}/factures";

    private final FacturePatrimoineService service;

    public FacturePatrimoineControleur(FacturePatrimoineService service) {
        this.service = service;
    }

    @GetMapping("/achats")
    @PreAuthorize(LIRE)
    public PageAchats achats(@RequestParam(defaultValue = "false") boolean sansFacture,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "50") int taille) {
        FacturePatrimoineService.PageAchats p = service.achats(sansFacture, page, taille);
        return new PageAchats(p.elements().stream().map(AchatVue::de).toList(), p.total(), p.page(), p.pages());
    }

    @GetMapping(FACTURES)
    @PreAuthorize(LIRE)
    public List<FactureVue> lister(@PathVariable String objet, @PathVariable Long id) {
        return service.lister(objet(objet), id).stream().map(f -> FactureVue.de(f, service.retirable(f))).toList();
    }

    @PostMapping(path = FACTURES, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public FactureVue joindre(@PathVariable String objet, @PathVariable Long id,
                              @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FactureVue.de(service.joindre(objet(objet), id, fichier.getOriginalFilename(), fichier.getContentType(), in), true);
        }
    }

    @GetMapping(FACTURES + "/{factureId}")
    @PreAuthorize(LIRE)
    public ResponseEntity<Resource> ouvrir(@PathVariable String objet, @PathVariable Long id, @PathVariable Long factureId) {
        FacturePatrimoineService.Fichier f = service.ouvrir(objet(objet), id, factureId);
        return ReponseFacture.de(f.infos(), f.contenu());
    }

    @DeleteMapping(FACTURES + "/{factureId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(GERER)
    public void retirer(@PathVariable String objet, @PathVariable Long id, @PathVariable Long factureId) {
        service.retirer(objet(objet), id, factureId);
    }

    /** Genre d'achat désigné par l'adresse : bien, licence ou maintenance. */
    private static ObjetFacture objet(String chemin) {
        return switch (chemin) {
            case "biens" -> ObjetFacture.BIEN;
            case "licences" -> ObjetFacture.LICENCE;
            case "maintenances" -> ObjetFacture.MAINTENANCE;
            default -> throw ErreurMetier.introuvable("Adresse inconnue.");
        };
    }

    public record PageAchats(List<AchatVue> elements, long total, int page, int pages) {
    }

    public record AchatVue(ObjetFacture objet, Long id, Long bienId, String reference, String libelle, LocalDate date,
                           String fournisseur, BigDecimal montant, long factures, boolean modifiable) {
        static AchatVue de(FacturePatrimoineService.Ligne l) {
            AchatsRequetes.Achat a = l.achat();
            return new AchatVue(a.objet(), a.id(), a.bienId(), a.reference(), a.libelle(), a.date(), a.fournisseur(),
                    a.montant(), a.factures(), l.modifiable());
        }
    }
}
