package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.service.PermisService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Permis de conduire des chauffeurs ; les droits sont contrôlés par {@link PermisService}. */
@RestController
@RequestMapping("/api/vehicules")
public class PermisControleur {

    private final PermisService service;

    public PermisControleur(PermisService service) {
        this.service = service;
    }

    public record PermisDuParc(List<PermisService.Permis> permis, List<PermisService.SansPermis> manquants) {
    }

    @GetMapping("/permis")
    public PermisDuParc lister() {
        return new PermisDuParc(service.lister(), service.manquants());
    }

    /** Vide si l'agent connecté n'a pas de permis enregistré. */
    @GetMapping("/mon-permis")
    public List<PermisService.Permis> mien() {
        return service.mien();
    }

    @PostMapping("/permis")
    @ResponseStatus(HttpStatus.CREATED)
    public PermisService.Permis creer(@RequestBody PermisService.SaisiePermis s) {
        return service.creer(s);
    }

    @PutMapping("/permis/{id}")
    public PermisService.Permis modifier(@PathVariable Long id, @RequestBody PermisService.SaisiePermis s) {
        return service.modifier(id, s);
    }

    @DeleteMapping("/permis/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        service.supprimer(id);
    }
}
