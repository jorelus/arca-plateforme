package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.domaine.FormationSuivie;
import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import ht.arca.plateforme.rh.domaine.Sanction;
import ht.arca.plateforme.rh.domaine.TypeSanction;
import ht.arca.plateforme.rh.service.DisciplineService;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.FormationService;
import ht.arca.plateforme.rh.service.ProtectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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

/**
 * Discipline, formations suivies, assurance et retraite d'un dossier. Mêmes droits que la famille et la
 * carrière. Discipline et numéros d'assurance et de pension sont masqués à l'administrateur qui utilise
 * « Voir comme cet agent », comme la rémunération.
 */
@RestController
@RequestMapping("/api/rh/agents/{id}")
public class DisciplineProtectionControleur {

    private static final String GERER = "hasAuthority('RH_DOSSIER_GERER')";
    private static final String MODIFIER = "hasAuthority('RH_DOSSIER_MODIFIER')";
    private static final String SUPPRIMER = "hasAuthority('RH_DOSSIER_SUPPRIMER')";

    private final DisciplineService discipline;
    private final FormationService formations;
    private final ProtectionService protection;

    public DisciplineProtectionControleur(DisciplineService discipline, FormationService formations,
                                          ProtectionService protection) {
        this.discipline = discipline;
        this.formations = formations;
        this.protection = protection;
    }

    public record SaisieSanction(TypeSanction type, LocalDate dateDecision, LocalDate dateNotification,
                                 @Size(max = 1000) String motif, LocalDate dateDebut, LocalDate dateFin,
                                 Integer joursRetenus, @Size(max = 150) String autorite, @Size(max = 150) String acte,
                                 @Size(max = 500) String recours) {
        DisciplineService.Saisie versService() {
            return new DisciplineService.Saisie(type, dateDecision, dateNotification, motif, dateDebut, dateFin,
                    joursRetenus, autorite, acte, recours);
        }
    }

    /** {@code effacementPrevu} : dans la liste, pour un blâme qu'aucune sanction n'a suivi. */
    public record SanctionVue(Long id, TypeSanction type, LocalDate dateDecision, LocalDate dateNotification,
                              String motif, LocalDate dateDebut, LocalDate dateFin, Integer joursRetenus,
                              String autorite, String acte, String recours, LocalDate effacementPrevu, int version) {
        static SanctionVue de(Sanction s, LocalDate effacement) {
            return new SanctionVue(s.getId(), s.getType(), s.getDateDecision(), s.getDateNotification(), s.getMotif(),
                    s.getDateDebut(), s.getDateFin(), s.getJoursRetenus(), s.getAutorite(), s.getActe(),
                    s.getRecours(), effacement, s.getVersion());
        }
    }

    public record DisciplineVue(boolean masquee, List<SanctionVue> sanctions) {
    }

    public record SaisieFormation(@Size(max = 200) String intitule, @Size(max = 200) String organisme,
                                  @Size(max = 150) String lieu, LocalDate dateDebut, LocalDate dateFin,
                                  Boolean certificatObtenu, @Size(max = 200) String certificat,
                                  @Size(max = 500) String observations) {
        FormationService.Saisie versService() {
            return new FormationService.Saisie(intitule, organisme, lieu, dateDebut, dateFin,
                    Boolean.TRUE.equals(certificatObtenu), certificat, observations);
        }
    }

    public record FormationVue(Long id, String intitule, String organisme, String lieu, LocalDate dateDebut,
                               LocalDate dateFin, boolean certificatObtenu, String certificat, String observations,
                               int version) {
        static FormationVue de(FormationSuivie f) {
            return new FormationVue(f.getId(), f.getIntitule(), f.getOrganisme(), f.getLieu(), f.getDateDebut(),
                    f.getDateFin(), f.isCertificatObtenu(), f.getCertificat(), f.getObservations(), f.getVersion());
        }
    }

    public record SaisieProtection(@Size(max = 150) String assureur, @Size(max = 50) String numeroAssurance,
                                   LocalDate assuranceDebut, LocalDate assuranceFin,
                                   @Size(max = 50) String numeroPension, LocalDate dateRetraitePrevue,
                                   Integer moisCotisesAilleurs, Integer moisSansCotisation,
                                   LocalDate retraiteAnticipeeDemandeeLe, @Size(max = 500) String observations) {
        ProtectionService.Saisie versService() {
            return new ProtectionService.Saisie(assureur, numeroAssurance, assuranceDebut, assuranceFin,
                    numeroPension, dateRetraitePrevue, moisCotisesAilleurs, moisSansCotisation,
                    retraiteAnticipeeDemandeeLe, observations);
        }
    }

    public record FicheVue(String assureur, String numeroAssurance, LocalDate assuranceDebut, LocalDate assuranceFin,
                           String numeroPension, LocalDate dateRetraitePrevue, Integer moisCotisesAilleurs,
                           Integer moisSansCotisation, LocalDate retraiteAnticipeeDemandeeLe, String observations,
                           int version) {
        static FicheVue de(ProtectionSociale p) {
            return new FicheVue(p.getAssureur(), p.getNumeroAssurance(), p.getAssuranceDebut(), p.getAssuranceFin(),
                    p.getNumeroPension(), p.getDateRetraitePrevue(), p.getMoisCotisesAilleurs(),
                    p.getMoisSansCotisation(), p.getRetraiteAnticipeeDemandeeLe(), p.getObservations(), p.getVersion());
        }
    }

    /**
     * {@code fiche} : null tant que rien n'est saisi. Les échéances sont calculées, jamais saisies ;
     * {@code pensionConcernee} : faux pour un stagiaire ou un consultant.
     */
    public record ProtectionVue(boolean masquee, FicheVue fiche, boolean pensionConcernee,
                                LocalDate retraiteAnticipeeLe, LocalDate retraiteNormaleLe, LocalDate age58Le,
                                LocalDate soixanteMoisLe, int moisCotises) {
    }

    @GetMapping("/sanctions")
    public DisciplineVue sanctions(@PathVariable Long id) {
        List<DisciplineService.Inscrite> toutes = discipline.lister(id);
        boolean masquee = DossierService.remunerationMasquee();
        return new DisciplineVue(masquee, masquee ? List.of() : toutes.stream().map(i -> SanctionVue.de(i.sanction(), i.effacement())).toList());
    }

    @PostMapping("/sanctions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public SanctionVue ajouterSanction(@PathVariable Long id, @Valid @RequestBody SaisieSanction s) {
        return SanctionVue.de(discipline.ajouter(id, s.versService()), null);
    }

    @PutMapping("/sanctions/{sanctionId}")
    @PreAuthorize(MODIFIER)
    public SanctionVue modifierSanction(@PathVariable Long id, @PathVariable Long sanctionId,
                                        @RequestParam(required = false) Integer version,
                                        @Valid @RequestBody SaisieSanction s) {
        return SanctionVue.de(discipline.modifier(id, sanctionId, s.versService(), version), null);
    }

    @DeleteMapping("/sanctions/{sanctionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerSanction(@PathVariable Long id, @PathVariable Long sanctionId) {
        discipline.supprimer(id, sanctionId);
    }

    @GetMapping("/formations")
    public List<FormationVue> formations(@PathVariable Long id) {
        return formations.lister(id).stream().map(FormationVue::de).toList();
    }

    @PostMapping("/formations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public FormationVue ajouterFormation(@PathVariable Long id, @Valid @RequestBody SaisieFormation s) {
        return FormationVue.de(formations.ajouter(id, s.versService()));
    }

    @PutMapping("/formations/{formationId}")
    @PreAuthorize(MODIFIER)
    public FormationVue modifierFormation(@PathVariable Long id, @PathVariable Long formationId,
                                          @RequestParam(required = false) Integer version,
                                          @Valid @RequestBody SaisieFormation s) {
        return FormationVue.de(formations.modifier(id, formationId, s.versService(), version));
    }

    @DeleteMapping("/formations/{formationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerFormation(@PathVariable Long id, @PathVariable Long formationId) {
        formations.supprimer(id, formationId);
    }

    @GetMapping("/protection")
    public ProtectionVue protection(@PathVariable Long id) {
        ProtectionService.Protection p = protection.consulter(id);
        boolean masquee = DossierService.remunerationMasquee();
        return new ProtectionVue(masquee, masquee ? null : p.fiche().map(FicheVue::de).orElse(null),
                p.echeances().concerne(), p.echeances().anticipeeLe(), p.echeances().normaleLe(),
                p.echeances().age58Le(), p.echeances().soixanteMoisLe(), p.echeances().moisCotises());
    }

    @PostMapping("/protection")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public ProtectionVue remplirProtection(@PathVariable Long id, @Valid @RequestBody SaisieProtection s) {
        protection.remplir(id, s.versService());
        return protection(id);
    }

    @PutMapping("/protection")
    @PreAuthorize(MODIFIER)
    public ProtectionVue modifierProtection(@PathVariable Long id, @RequestParam(required = false) Integer version,
                                            @Valid @RequestBody SaisieProtection s) {
        protection.modifier(id, s.versService(), version);
        return protection(id);
    }
}
