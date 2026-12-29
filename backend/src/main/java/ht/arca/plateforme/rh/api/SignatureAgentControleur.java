package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.service.ImageSignature;
import ht.arca.plateforme.rh.service.SignatureAgentService;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signature de l'agent dans son dossier (Orelus, 28 déc. 2026). */
@RestController
@RequestMapping("/api/rh/agents/{id}/signatures")
public class SignatureAgentControleur {

    private final SignatureAgentService service;

    public SignatureAgentControleur(SignatureAgentService service) {
        this.service = service;
    }

    /** La signature en cours d'abord, puis les anciennes ; pour l'agent et la RH. */
    @GetMapping
    public List<SignatureVue> historique(@PathVariable Long id) {
        return service.historique(id).stream().map(s -> new SignatureVue(s.id(), ImageSignature.enAdresse(s.image()), s.motif(),
                s.enregistreeLe(), s.remplaceeLe())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_DOSSIER_GERER')")
    public List<SignatureVue> enregistrer(@PathVariable Long id, @RequestBody Saisie s) {
        service.enregistrer(id, s.image(), s.motif());
        return historique(id);
    }

    /** {@code motif} : obligatoire quand la signature en remplace une autre. */
    public record Saisie(String image, String motif) {
    }

    public record SignatureVue(Long id, String image, String motif, Instant enregistreeLe, Instant remplaceeLe) {
    }
}
