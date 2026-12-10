package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.domaine.EcartSysadec;
import ht.arca.plateforme.agrement.domaine.ImportSysadec;
import ht.arca.plateforme.agrement.service.RepriseSysadecService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reprise des compagnies depuis SYSADEC : imports et écarts à valider (CER-01, section 8.4). */
@RestController
@RequestMapping("/api/agrement/sysadec")
@PreAuthorize("hasAuthority('AGREMENT_COMPAGNIE_GERER')")
public class SysadecControleur {

    private final RepriseSysadecService service;

    public SysadecControleur(RepriseSysadecService service) {
        this.service = service;
    }

    @GetMapping("/imports")
    public ImportsVue imports() {
        return new ImportsVue(service.source(), service.derniersImports().stream().map(ImportVue::de).toList());
    }

    /** Lance un import tout de suite (en plus de celui de la nuit). */
    @PostMapping("/imports")
    public ImportVue lancer() {
        return ImportVue.de(service.lancer());
    }

    @GetMapping("/ecarts")
    public PageVue<EcartVue> ecarts(@RequestParam(required = false) EcartSysadec.Statut statut,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "50") int taille) {
        return PageVue.de(service.ecarts(statut, PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), 200))),
                EcartVue::de);
    }

    @PostMapping("/ecarts/{id}/acceptation")
    public EcartVue accepter(@PathVariable Long id, @RequestBody(required = false) SaisieAcceptation s) {
        SaisieAcceptation a = s == null ? new SaisieAcceptation(null, null, null, null) : s;
        return EcartVue.de(service.accepter(id, new RepriseSysadecService.Acceptation(a.typeId(), a.rattacherA(),
                a.controlee()), a.version()));
    }

    @PostMapping("/ecarts/{id}/rejet")
    public EcartVue rejeter(@PathVariable Long id, @Valid @RequestBody SaisieRejet s) {
        return EcartVue.de(service.rejeter(id, s.motif(), s.version()));
    }

    /** Reprise initiale : accepte plusieurs nouveautés d'un coup (fiches à contrôler ensuite). */
    @PostMapping("/ecarts/acceptation-groupee")
    public RepriseSysadecService.ResultatGroupe accepterGroupe(@Valid @RequestBody SaisieGroupe s) {
        return service.accepterNouveautes(s.ids());
    }

    public record SaisieAcceptation(Long typeId, Long rattacherA, Boolean controlee, Integer version) {
    }

    public record SaisieRejet(@NotBlank(message = "Le motif est obligatoire.") @Size(max = 500, message = "500 caractères au plus.") String motif,
                              Integer version) {
    }

    public record SaisieGroupe(@NotEmpty(message = "Choisissez au moins un écart.") @Size(max = 500) List<Long> ids) {
    }

    public record ImportsVue(String source, List<ImportVue> imports) {
    }

    public record ImportVue(Long id, String source, Instant debut, Instant fin, String statut, int lues,
                            int nouveautes, int changements, int disparues, String message) {
        static ImportVue de(ImportSysadec i) {
            return new ImportVue(i.getId(), i.getSource(), i.getDebut(), i.getFin(), i.getStatut(), i.getLues(),
                    i.getNouveautes(), i.getChangements(), i.getDisparues(), i.getMessage());
        }
    }

    public record EcartVue(Long id, String sysadecId, EcartSysadec.Nature nature, Long compagnieId,
                           Map<String, Object> donnees, Map<String, Object> differences, EcartSysadec.Statut statut,
                           String motif, Instant detecteLe, Instant traiteLe, int version) {
        static EcartVue de(EcartSysadec e) {
            return new EcartVue(e.getId(), e.getSysadecId(), e.getNature(), e.getCompagnieId(), e.getDonnees(),
                    e.getDifferences(), e.getStatut(), e.getMotif(), e.getDetecteLe(), e.getTraiteLe(), e.getVersion());
        }
    }
}
