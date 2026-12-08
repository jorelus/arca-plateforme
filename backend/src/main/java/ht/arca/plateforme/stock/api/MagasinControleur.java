package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.service.MagasinService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

/** Magasins (D-30). */
@RestController
@RequestMapping("/api/stock/magasins")
public class MagasinControleur {

    private final MagasinService service;

    public MagasinControleur(MagasinService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('STOCK_GERER', 'STOCK_CONSULTER', 'STOCK_MAGASIN_GERER')")
    public List<MagasinVue> lister() {
        return service.lister().stream().map(MagasinVue::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_MAGASIN_GERER')")
    public MagasinVue creer(@Valid @RequestBody SaisieMagasin s) {
        return MagasinVue.de(service.creer(s.versService()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('STOCK_MAGASIN_GERER')")
    public MagasinVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieMagasin s) {
        return MagasinVue.de(service.modifier(id, s.versService(), s.version()));
    }

    public record SaisieMagasin(
            @NotBlank(message = "Le code est obligatoire.") String code,
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 150, message = "150 caractères au plus.") String libelle,
            @NotNull(message = "Le service gestionnaire est obligatoire.") Long directionId,
            Boolean actif,
            Integer version) {
        MagasinService.Saisie versService() {
            return new MagasinService.Saisie(code, libelle, directionId, actif);
        }
    }

    public record MagasinVue(Long id, String code, String libelle, Long directionId, boolean actif, int version) {
        static MagasinVue de(Magasin m) {
            return new MagasinVue(m.getId(), m.getCode(), m.getLibelle(), m.getDirectionId(), m.isActif(), m.getVersion());
        }
    }
}
