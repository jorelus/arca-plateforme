package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.service.AutorisationDgaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Pouvoirs que le DG donne au DGA : le DG les gère, le DGA et l'auditeur interne les voient. */
@RestController
@RequestMapping("/api/pouvoirs-dga")
public class PouvoirsDgaControleur {

    private final AutorisationDgaService service;

    public PouvoirsDgaControleur(AutorisationDgaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SOCLE_DGA_LIRE')")
    public AutorisationDgaService.Vue consulter() {
        return service.consulter();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_DGA_AUTORISER')")
    public void autoriser(@RequestBody AutorisationDgaService.Saisie saisie) {
        service.autoriser(saisie);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_DGA_AUTORISER')")
    public void retirer(@PathVariable Long id) {
        service.retirer(id);
    }
}
