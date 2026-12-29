package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.service.InterimService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Intérim des responsables en congé ; {@code demandeId} est la demande de congé. */
@RestController
@RequestMapping("/api/rh/interims")
public class InterimControleur {

    private static final String DECIDER = "hasAuthority('RH_INTERIM_DESIGNER')";
    private static final String ATTRIBUER = "hasAuthority('SOCLE_ROLE_ATTRIBUER')";

    private final InterimService interims;

    public InterimControleur(InterimService interims) {
        this.interims = interims;
    }

    @GetMapping
    @PreAuthorize(DECIDER + " or " + ATTRIBUER)
    public List<InterimService.Vue> lister() {
        return interims.lister();
    }

    @GetMapping("/{demandeId}/candidats")
    @PreAuthorize(DECIDER)
    public List<InterimService.Candidat> candidats(@PathVariable Long demandeId) {
        return interims.candidats(demandeId);
    }

    @PostMapping("/{demandeId}/designation")
    @PreAuthorize(DECIDER)
    public InterimService.Vue designer(@PathVariable Long demandeId, @Valid @RequestBody Designation s) {
        return interims.designer(demandeId, s.remplacantId(), s.motif());
    }

    @PostMapping("/{demandeId}/exterieur")
    @PreAuthorize(DECIDER)
    public InterimService.Vue confierAUnExterieur(@PathVariable Long demandeId, @Valid @RequestBody Exterieur s) {
        return interims.confierAUnExterieur(demandeId, s.nom(), s.fonction(), s.acte());
    }

    @PostMapping("/{demandeId}/sans-interim")
    @PreAuthorize(DECIDER)
    public InterimService.Vue sansInterim(@PathVariable Long demandeId, @Valid @RequestBody Motif s) {
        return interims.sansInterim(demandeId, s.motif());
    }

    @PostMapping("/{demandeId}/activation")
    @PreAuthorize(ATTRIBUER)
    public InterimService.Vue activer(@PathVariable Long demandeId, @Valid @RequestBody Activation s) {
        return interims.activer(demandeId, s.attributionIds());
    }

    @PostMapping("/{demandeId}/fin")
    @PreAuthorize(ATTRIBUER)
    public InterimService.Vue terminer(@PathVariable Long demandeId, @Valid @RequestBody Motif s) {
        return interims.terminer(demandeId, s.motif());
    }

    public record Designation(@NotNull(message = "Choisissez le remplaçant.") Long remplacantId,
                              @Size(max = 500, message = "Le motif tient en 500 caractères.") String motif) {
    }

    /** Intérimaire du DG extérieur à l'ARCA ; {@code acte} : référence de l'écrit, facultative. */
    public record Exterieur(@Size(max = 150, message = "Le nom tient en 150 caractères.") String nom,
                            @Size(max = 200, message = "La fonction tient en 200 caractères.") String fonction,
                            @Size(max = 200, message = "La référence tient en 200 caractères.") String acte) {
    }

    public record Activation(@NotNull(message = "Choisissez les rôles à ouvrir.") List<Long> attributionIds) {
    }

    public record Motif(@Size(max = 500, message = "Le motif tient en 500 caractères.") String motif) {
    }
}
