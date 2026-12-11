package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.domaine.ModeleCertificat;
import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import ht.arca.plateforme.agrement.domaine.TypeCompagnie;
import ht.arca.plateforme.agrement.service.ChampsCertificat;
import ht.arca.plateforme.agrement.service.ParametrageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

/** Paramétrage du module : types de compagnie, modèles de certificat, signataire (CER-05, CER-06). */
@RestController
@RequestMapping("/api/agrement")
public class ParametrageControleur {

    static final String MODULE = "hasAnyAuthority('AGREMENT_NOM_RECHERCHER', 'AGREMENT_REGISTRE_CONSULTER', "
            + "'AGREMENT_COMPAGNIE_GERER', 'AGREMENT_CERTIFICAT_GENERER', 'AGREMENT_PARAMETRER')";

    private final ParametrageService service;

    public ParametrageControleur(ParametrageService service) {
        this.service = service;
    }

    @GetMapping("/types")
    @PreAuthorize(MODULE)
    public List<TypeVue> types() {
        return service.types().stream().map(TypeVue::de).toList();
    }

    @PostMapping("/types")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('AGREMENT_PARAMETRER')")
    public TypeVue creerType(@Valid @RequestBody SaisieType s) {
        return TypeVue.de(service.creerType(s.versService()));
    }

    @PutMapping("/types/{id}")
    @PreAuthorize("hasAuthority('AGREMENT_PARAMETRER')")
    public TypeVue modifierType(@PathVariable Long id, @Valid @RequestBody SaisieType s) {
        return TypeVue.de(service.modifierType(id, s.versService(), s.version()));
    }

    @GetMapping("/modeles")
    @PreAuthorize("hasAnyAuthority('AGREMENT_PARAMETRER', 'AGREMENT_CERTIFICAT_GENERER')")
    public List<ModeleVue> modeles() {
        return service.modeles().stream().map(ModeleVue::de).toList();
    }

    @PutMapping("/modeles/{id}")
    @PreAuthorize("hasAuthority('AGREMENT_PARAMETRER')")
    public ModeleVue modifierModele(@PathVariable Long id, @Valid @RequestBody SaisieModele s) {
        return ModeleVue.de(service.modifierModele(id,
                new ParametrageService.SaisieModele(null, s.titre(), s.texte(), s.mentionBas()), s.version()));
    }

    /** Champs utilisables dans le texte d'un modèle, avec leur description. */
    @GetMapping("/modeles/champs")
    @PreAuthorize("hasAuthority('AGREMENT_PARAMETRER')")
    public Map<String, String> champs() {
        return ChampsCertificat.CHAMPS;
    }

    @GetMapping("/parametres")
    @PreAuthorize("hasAnyAuthority('AGREMENT_PARAMETRER', 'AGREMENT_CERTIFICAT_GENERER')")
    public ParametresVue parametres() {
        return ParametresVue.de(service.parametres());
    }

    @PutMapping("/parametres")
    @PreAuthorize("hasAuthority('AGREMENT_PARAMETRER')")
    public ParametresVue modifierParametres(@Valid @RequestBody SaisieParametres s) {
        return ParametresVue.de(service.modifierParametres(new ParametrageService.SaisieParametres(
                s.signataireNom(), s.signataireFonction(), s.seuilSimilarite(), s.formatNumero()), s.version()));
    }

    public record SaisieType(
            @NotBlank(message = "Le code est obligatoire.") String code,
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 100, message = "100 caractères au plus.") String libelle,
            Boolean actif,
            Integer version) {
        ParametrageService.SaisieType versService() {
            return new ParametrageService.SaisieType(code, libelle, actif);
        }
    }

    public record SaisieModele(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = 200, message = "200 caractères au plus.") String titre,
            @NotBlank(message = "Le texte est obligatoire.") @Size(max = 4000, message = "4 000 caractères au plus.") String texte,
            @Size(max = 500, message = "500 caractères au plus.") String mentionBas,
            Integer version) {
    }

    public record SaisieParametres(
            @Size(max = 150, message = "150 caractères au plus.") String signataireNom,
            @Size(max = 150, message = "150 caractères au plus.") String signataireFonction,
            BigDecimal seuilSimilarite,
            String formatNumero,
            Integer version) {
    }

    public record TypeVue(Long id, String code, String libelle, boolean actif, int version) {
        static TypeVue de(TypeCompagnie t) {
            return new TypeVue(t.getId(), t.getCode(), t.getLibelle(), t.isActif(), t.getVersion());
        }
    }

    public record ModeleVue(Long id, Long typeId, String typeLibelle, String titre, String texte, String mentionBas,
                            boolean actif, Instant modifieLe, int version) {
        static ModeleVue de(ModeleCertificat m) {
            return new ModeleVue(m.getId(), m.getType().getId(), m.getType().getLibelle(), m.getTitre(), m.getTexte(),
                    m.getMentionBas(), m.isActif(), m.getModifieLe() != null ? m.getModifieLe() : m.getCreeLe(),
                    m.getVersion());
        }
    }

    public record ParametresVue(String signataireNom, String signataireFonction, BigDecimal seuilSimilarite,
                                String formatNumero, int version) {
        static ParametresVue de(ParametresAgrement p) {
            return new ParametresVue(p.getSignataireNom(), p.getSignataireFonction(), p.getSeuilSimilarite(),
                    p.getFormatNumero(), p.getVersion());
        }
    }
}
