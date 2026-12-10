package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.service.PublicationSiteService;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Copie de nuit des noms vers le site web (CER-10) : historique, envoi immédiat, aperçu du fichier. */
@RestController
@RequestMapping("/api/agrement/site-web")
@PreAuthorize("hasAuthority('AGREMENT_COMPAGNIE_GERER')")
public class SiteWebControleur {

    private final PublicationSiteService service;

    public SiteWebControleur(PublicationSiteService service) {
        this.service = service;
    }

    public record PublicationsVue(String destination, boolean configuree, int nombreActuel,
                                  List<PublicationSiteService.Publication> publications) {
    }

    @GetMapping("/publications")
    public PublicationsVue publications() {
        return new PublicationsVue(service.destination(), service.configuree(), service.liste().nombre(),
                service.dernieres());
    }

    /** Envoie la liste tout de suite (en plus de l'envoi de la nuit). */
    @PostMapping("/publications")
    public PublicationSiteService.Publication publier() {
        return service.publier();
    }

    /** Le fichier tel qu'il partirait maintenant, pour le donner à l'équipe du site. */
    @GetMapping("/liste")
    public ResponseEntity<byte[]> liste() {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"noms-arca.json\"")
                .body(service.contenu(service.liste()));
    }
}
