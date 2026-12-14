package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.service.TableauDeBordAdministration;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Accueil de l'administrateur système : état des comptes et des rôles dans sa portée. */
@RestController
public class AdministrationControleur {

    private final TableauDeBordAdministration tableau;

    public AdministrationControleur(TableauDeBordAdministration tableau) {
        this.tableau = tableau;
    }

    @GetMapping("/api/administration/tableau-de-bord")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_LIRE')")
    public TableauDeBordAdministration.TableauDeBord tableauDeBord() {
        return tableau.calculer();
    }
}
