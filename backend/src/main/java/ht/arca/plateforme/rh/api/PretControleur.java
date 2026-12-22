package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.domaine.TypePret;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.PretService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Prêts d'un agent : mêmes droits que le dossier, masqués en « Voir comme cet agent » comme la rémunération. */
@RestController
@RequestMapping("/api/rh/agents/{id}/prets")
public class PretControleur {

    private final PretService prets;
    private final BanqueDepot banques;

    public PretControleur(PretService prets, BanqueDepot banques) {
        this.prets = prets;
        this.banques = banques;
    }

    public record SaisiePret(TypePret type, String banqueCode, BigDecimal montant, LocalDate datePret,
                             LocalDate rembourseLe) {
        PretService.Saisie versService() {
            return new PretService.Saisie(type, banqueCode, montant, datePret, rembourseLe);
        }
    }

    public record PretVue(Long id, TypePret type, String banqueCode, String banque, BigDecimal montant,
                          LocalDate datePret, LocalDate rembourseLe, int version) {
    }

    public record PretsVue(boolean masquee, List<PretVue> prets) {
    }

    @GetMapping
    public PretsVue lister(@PathVariable Long id) {
        List<Pret> tous = prets.lister(id);
        boolean masquee = DossierService.remunerationMasquee();
        return new PretsVue(masquee, masquee ? List.of() : tous.stream().map(this::vue).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_DOSSIER_GERER')")
    public PretVue ajouter(@PathVariable Long id, @Valid @RequestBody SaisiePret s) {
        return vue(prets.ajouter(id, s.versService()));
    }

    @PutMapping("/{pretId}")
    @PreAuthorize("hasAuthority('RH_DOSSIER_MODIFIER')")
    public PretVue modifier(@PathVariable Long id, @PathVariable Long pretId,
                            @RequestParam(required = false) Integer version, @Valid @RequestBody SaisiePret s) {
        return vue(prets.modifier(id, pretId, s.versService(), version));
    }

    @DeleteMapping("/{pretId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('RH_DOSSIER_SUPPRIMER')")
    public void supprimer(@PathVariable Long id, @PathVariable Long pretId) {
        prets.supprimer(id, pretId);
    }

    private PretVue vue(Pret p) {
        String banque = p.getBanqueCode() == null ? null
                : banques.findById(p.getBanqueCode()).map(Banque::getLibelle).orElse(p.getBanqueCode());
        return new PretVue(p.getId(), p.getType(), p.getBanqueCode(), banque, p.getMontant(), p.getDatePret(),
                p.getRembourseLe(), p.getVersion());
    }
}
