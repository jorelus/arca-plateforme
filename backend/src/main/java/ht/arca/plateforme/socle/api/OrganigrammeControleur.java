package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.domaine.Departement;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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

/** Organigramme : directions, unités, services et sections (SOC-06). */
@RestController
@RequestMapping("/api/directions")
public class OrganigrammeControleur {

    private final OrganigrammeService service;

    public OrganigrammeControleur(OrganigrammeService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SOCLE_ORGANIGRAMME_LIRE')")
    public List<DirectionVue> lister() {
        return service.lister().stream().map(DirectionVue::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SOCLE_ORGANIGRAMME_GERER')")
    public DirectionVue creer(@Valid @RequestBody SaisieDirection s) {
        return DirectionVue.de(service.creer(s.versService()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SOCLE_ORGANIGRAMME_GERER')")
    public DirectionVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieDirection s) {
        return DirectionVue.de(service.modifier(id, s.versService(), s.version()));
    }

    @PostMapping("/{id}/retrait")
    @PreAuthorize("hasAuthority('SOCLE_ORGANIGRAMME_GERER')")
    public DirectionVue retirer(@PathVariable Long id, @RequestBody DemandeRetrait d) {
        return DirectionVue.de(service.retirer(id, d.dateFin(), d.version()));
    }

    public record SaisieDirection(
            @Size(max = 20, message = "20 caractères au plus.") String code, // vide : attribué automatiquement
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 150, message = "150 caractères au plus.") String libelle,
            @Size(max = 20, message = "20 caractères au plus.") String sigle,
            @NotNull(message = "Le niveau est obligatoire.") TypeDirection type,
            Long parentId,
            Long responsableId,
            LocalDate dateDebut,
            Departement departement,
            @Size(max = 100, message = "100 caractères au plus.") String localite,
            Integer version,
            Long adjointId) {

        OrganigrammeService.Saisie versService() {
            return new OrganigrammeService.Saisie(code, libelle, sigle, type, parentId, responsableId, dateDebut, departement, localite,
                    adjointId);
        }
    }

    public record DemandeRetrait(LocalDate dateFin, Integer version) {
    }

    public record DirectionVue(Long id, String code, String libelle, String sigle, TypeDirection type,
                               Long parentId, Long responsableId, String titreResponsable,
                               Long adjointId, String titreAdjoint,
                               Departement departement, String localite,
                               boolean actif, LocalDate dateDebut, LocalDate dateFin, int version) {
        static DirectionVue de(Direction d) {
            return new DirectionVue(d.getId(), d.getCode(), d.getLibelle(), d.getSigle(), d.getType(),
                    d.getParent() == null ? null : d.getParent().getId(), d.getResponsableId(),
                    d.getType().titreResponsable(), d.getAdjointId(), d.getType().titreAdjoint(), d.getDepartement(), d.getLocalite(),
                    d.isActif(),
                    d.getDateDebut(), d.getDateFin(), d.getVersion());
        }
    }
}
