package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.domaine.Categorie;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Lieu;
import ht.arca.plateforme.patrimoine.service.ParametresPatrimoineService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Catégories de biens (INF-11) et lieux. */
@RestController
@RequestMapping("/api/patrimoine")
public class ParametresPatrimoineControleur {

    static final String GERER = "hasAnyAuthority('PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_LOGISTIQUE_GERER')";
    static final String LIRE = "hasAnyAuthority('PATRIMOINE_INFORMATIQUE_GERER', 'PATRIMOINE_LOGISTIQUE_GERER', 'PATRIMOINE_CONSULTER')";

    private final ParametresPatrimoineService service;

    public ParametresPatrimoineControleur(ParametresPatrimoineService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    @PreAuthorize(LIRE)
    public List<CategorieVue> categories() {
        return service.categories().stream().map(CategorieVue::de).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public CategorieVue creerCategorie(@RequestBody SaisieCategorie s) {
        return CategorieVue.de(service.creerCategorie(s.versService()));
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize(GERER)
    public CategorieVue modifierCategorie(@PathVariable Long id, @RequestBody SaisieCategorie s) {
        return CategorieVue.de(service.modifierCategorie(id, s.versService(), s.version()));
    }

    @GetMapping("/lieux")
    @PreAuthorize(LIRE)
    public List<LieuVue> lieux() {
        return service.lieux().stream().map(LieuVue::de).toList();
    }

    @PostMapping("/lieux")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public LieuVue creerLieu(@RequestBody SaisieLieu s) {
        return LieuVue.de(service.creerLieu(s.versService()));
    }

    @PutMapping("/lieux/{id}")
    @PreAuthorize(GERER)
    public LieuVue modifierLieu(@PathVariable Long id, @RequestBody SaisieLieu s) {
        return LieuVue.de(service.modifierLieu(id, s.versService(), s.version()));
    }

    public record SaisieCategorie(String code, String libelle, Domaine domaine, Boolean champsInformatiques,
                                  Boolean actif, Integer version) {
        ParametresPatrimoineService.SaisieCategorie versService() {
            return new ParametresPatrimoineService.SaisieCategorie(code, libelle, domaine, champsInformatiques, actif);
        }
    }

    public record SaisieLieu(String libelle, String batiment, String etage, Long directionId, Boolean actif,
                             Integer version) {
        ParametresPatrimoineService.SaisieLieu versService() {
            return new ParametresPatrimoineService.SaisieLieu(libelle, batiment, etage, directionId, actif);
        }
    }

    public record CategorieVue(Long id, String code, String libelle, Domaine domaine, boolean champsInformatiques,
                               boolean actif, int version) {
        static CategorieVue de(Categorie c) {
            return new CategorieVue(c.getId(), c.getCode(), c.getLibelle(), c.getDomaine(), c.isChampsInformatiques(),
                    c.isActif(), c.getVersion());
        }
    }

    public record LieuVue(Long id, String libelle, String batiment, String etage, Long directionId, boolean actif,
                          int version) {
        static LieuVue de(Lieu l) {
            return new LieuVue(l.getId(), l.getLibelle(), l.getBatiment(), l.getEtage(), l.getDirectionId(),
                    l.isActif(), l.getVersion());
        }
    }
}
