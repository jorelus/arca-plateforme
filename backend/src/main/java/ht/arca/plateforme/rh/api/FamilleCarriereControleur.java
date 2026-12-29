package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.LienProche;
import ht.arca.plateforme.rh.domaine.MotifDisponibilite;
import ht.arca.plateforme.rh.domaine.Proche;
import ht.arca.plateforme.rh.domaine.TypeEvenementCarriere;
import ht.arca.plateforme.rh.service.CarriereService;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.FamilleService;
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
 * Famille et événements de carrière d'un dossier. Lecture : l'agent lui-même et les gestionnaires RH
 * (revérifié par le service) ; ajout, modification et retrait selon les droits à la DRH (V6_08).
 */
@RestController
@RequestMapping("/api/rh/agents/{id}")
public class FamilleCarriereControleur {

    private static final String GERER = "hasAuthority('RH_DOSSIER_GERER')";
    private static final String MODIFIER = "hasAuthority('RH_DOSSIER_MODIFIER')";
    private static final String SUPPRIMER = "hasAuthority('RH_DOSSIER_SUPPRIMER')";

    private final FamilleService famille;
    private final CarriereService carriere;

    public FamilleCarriereControleur(FamilleService famille, CarriereService carriere) {
        this.famille = famille;
        this.carriere = carriere;
    }

    public record SaisieProche(LienProche lien, @Size(max = 100) String nom, @Size(max = 100) String prenom,
                               String sexe, LocalDate dateNaissance, @Size(max = 30) String telephone,
                               Boolean aCharge, Boolean beneficiairePension, Boolean incapacite,
                               @Size(max = 300) String observations) {
        FamilleService.Saisie versService() {
            return new FamilleService.Saisie(lien, nom, prenom, sexe, dateNaissance, telephone,
                    Boolean.TRUE.equals(aCharge), Boolean.TRUE.equals(beneficiairePension),
                    Boolean.TRUE.equals(incapacite), observations);
        }
    }

    public record ProcheVue(Long id, LienProche lien, String nom, String prenom, String sexe, LocalDate dateNaissance,
                            String telephone, boolean aCharge, boolean beneficiairePension, boolean incapacite,
                            String observations, int version) {
        static ProcheVue de(Proche p) {
            return new ProcheVue(p.getId(), p.getLien(), p.getNom(), p.getPrenom(), p.getSexe(), p.getDateNaissance(),
                    p.getTelephone(), p.isACharge(), p.isBeneficiairePension(),
                    // Donnée de santé : cachée en « Voir comme cet agent ».
                    p.isIncapacite() && !DossierService.remunerationMasquee(), p.getObservations(), p.getVersion());
        }
    }

    /** {@code appliquerAuDossier} : à l'ajout seulement, reporte le statut et le poste au dossier. */
    public record SaisieEvenement(TypeEvenementCarriere type, LocalDate dateEffet, LocalDate dateFin,
                                  MotifDisponibilite motifDisponibilite, @Size(max = 150) String poste,
                                  @Size(max = 100) String grade, @Size(max = 200) String organisme,
                                  @Size(max = 150) String acte, @Size(max = 500) String observations,
                                  Boolean appliquerAuDossier) {
        CarriereService.Saisie versService() {
            return new CarriereService.Saisie(type, dateEffet, dateFin, motifDisponibilite, poste, grade, organisme,
                    acte, observations);
        }
    }

    public record EvenementVue(Long id, TypeEvenementCarriere type, LocalDate dateEffet, LocalDate dateFin,
                               MotifDisponibilite motifDisponibilite, String poste, String grade, String organisme,
                               String acte, String observations, int version) {
        static EvenementVue de(EvenementCarriere e) {
            return new EvenementVue(e.getId(), e.getType(), e.getDateEffet(), e.getDateFin(),
                    e.getMotifDisponibilite(), e.getPoste(), e.getGrade(), e.getOrganisme(), e.getActe(),
                    e.getObservations(), e.getVersion());
        }
    }

    /** Position hors activité à ce jour ; {@code echue} : date de fin passée, réintégration à enregistrer. */
    public record PositionVue(TypeEvenementCarriere type, LocalDate depuis, LocalDate jusquau, boolean echue) {
    }

    public record CarriereVue(List<EvenementVue> evenements, PositionVue position) {
    }

    @GetMapping("/proches")
    public List<ProcheVue> proches(@PathVariable Long id) {
        return famille.lister(id).stream().map(ProcheVue::de).toList();
    }

    @PostMapping("/proches")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public ProcheVue ajouterProche(@PathVariable Long id, @Valid @RequestBody SaisieProche s) {
        return ProcheVue.de(famille.ajouter(id, s.versService()));
    }

    @PutMapping("/proches/{procheId}")
    @PreAuthorize(MODIFIER)
    public ProcheVue modifierProche(@PathVariable Long id, @PathVariable Long procheId,
                                    @RequestParam(required = false) Integer version,
                                    @Valid @RequestBody SaisieProche s) {
        return ProcheVue.de(famille.modifier(id, procheId, s.versService(), version));
    }

    @DeleteMapping("/proches/{procheId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerProche(@PathVariable Long id, @PathVariable Long procheId) {
        famille.supprimer(id, procheId);
    }

    @GetMapping("/carriere")
    public CarriereVue carriere(@PathVariable Long id) {
        CarriereService.Carriere c = carriere.consulter(id);
        return new CarriereVue(c.evenements().stream().map(EvenementVue::de).toList(),
                c.position().map(p -> new PositionVue(p.evenement().getType(), p.evenement().getDateEffet(),
                        p.evenement().getDateFin(), p.echue())).orElse(null));
    }

    @PostMapping("/carriere")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public EvenementVue ajouterEvenement(@PathVariable Long id, @Valid @RequestBody SaisieEvenement s) {
        return EvenementVue.de(carriere.ajouter(id, s.versService(), Boolean.TRUE.equals(s.appliquerAuDossier())));
    }

    @PutMapping("/carriere/{evenementId}")
    @PreAuthorize(MODIFIER)
    public EvenementVue modifierEvenement(@PathVariable Long id, @PathVariable Long evenementId,
                                          @RequestParam(required = false) Integer version,
                                          @Valid @RequestBody SaisieEvenement s) {
        return EvenementVue.de(carriere.modifier(id, evenementId, s.versService(), version));
    }

    @DeleteMapping("/carriere/{evenementId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerEvenement(@PathVariable Long id, @PathVariable Long evenementId) {
        carriere.supprimer(id, evenementId);
    }
}
