package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.service.RoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Rôles et permissions (A.4). */
@RestController
public class RoleControleur {

    private final RoleService service;

    public RoleControleur(RoleService service) {
        this.service = service;
    }

    @GetMapping("/api/roles")
    @PreAuthorize("hasAnyAuthority('SOCLE_ROLE_LIRE', 'SOCLE_ROLE_ATTRIBUER')")
    public List<RoleVue> lister() {
        return service.lister().stream().map(RoleVue::de).toList();
    }

    @GetMapping("/api/permissions")
    @PreAuthorize("hasAuthority('SOCLE_ROLE_LIRE')")
    public List<PermissionVue> permissions() {
        return service.permissions().stream().map(PermissionVue::de).toList();
    }

    @PostMapping("/api/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SOCLE_ROLE_GERER')")
    public RoleVue creer(@Valid @RequestBody SaisieRole s) {
        return RoleVue.de(service.creer(s.versService()));
    }

    @PutMapping("/api/roles/{id}")
    @PreAuthorize("hasAuthority('SOCLE_ROLE_GERER')")
    public RoleVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieRole s) {
        return RoleVue.de(service.modifier(id, s.versService(), s.version()));
    }

    public record SaisieRole(
            String code,
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 150, message = "150 caractères au plus.") String libelle,
            @Size(max = 500, message = "500 caractères au plus.") String description,
            Module module,
            Set<Long> permissionIds,
            Boolean exige2fa,
            Boolean actif,
            Integer version) {

        RoleService.Saisie versService() {
            return new RoleService.Saisie(code, libelle, description, module, permissionIds, exige2fa, actif);
        }
    }

    public record PermissionVue(Long id, String code, Module module, String libelle, boolean sensible) {
        static PermissionVue de(Permission p) {
            return new PermissionVue(p.getId(), p.getCode(), p.getModule(), p.getLibelle(), p.isSensible());
        }
    }

    public record RoleVue(Long id, String code, String libelle, String description, Module module, boolean systeme,
                          boolean exige2fa, boolean actif, List<PermissionVue> permissions, int version) {
        static RoleVue de(Role r) {
            return new RoleVue(r.getId(), r.getCode(), r.getLibelle(), r.getDescription(), r.getModule(),
                    r.isSysteme(), r.isExige2fa(), r.isActif(),
                    r.getPermissions().stream().map(PermissionVue::de)
                            .sorted(Comparator.comparing(PermissionVue::code)).toList(),
                    r.getVersion());
        }
    }
}
