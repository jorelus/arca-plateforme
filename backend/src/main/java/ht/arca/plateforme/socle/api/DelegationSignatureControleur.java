package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.service.DelegationSignatureService;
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

/** Délégation de signature du DG au DGA : le DG la gère, le DGA et l'auditeur interne la voient. */
@RestController
@RequestMapping("/api/delegation-signature")
public class DelegationSignatureControleur {

    private final DelegationSignatureService service;

    public DelegationSignatureControleur(DelegationSignatureService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SOCLE_SIGNATURE_LIRE')")
    public DelegationSignatureService.Vue consulter() {
        return service.consulter();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_SIGNATURE_DELEGUER')")
    public void deleguer(@RequestBody DelegationSignatureService.Saisie saisie) {
        service.deleguer(saisie);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_SIGNATURE_DELEGUER')")
    public void retirer(@PathVariable Long id) {
        service.retirer(id);
    }
}
