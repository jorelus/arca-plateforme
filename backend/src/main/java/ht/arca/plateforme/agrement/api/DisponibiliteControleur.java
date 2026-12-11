package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.service.DisponibiliteService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recherche de disponibilité d'un nom, au guichet (CER-02). */
@RestController
@RequestMapping("/api/agrement/disponibilite")
public class DisponibiliteControleur {

    private final DisponibiliteService service;

    public DisponibiliteControleur(DisponibiliteService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('AGREMENT_NOM_RECHERCHER', 'AGREMENT_COMPAGNIE_GERER')")
    public DisponibiliteService.Reponse verifier(@RequestParam String nom) {
        return service.verifier(nom);
    }
}
