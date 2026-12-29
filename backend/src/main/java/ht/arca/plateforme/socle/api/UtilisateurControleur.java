package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.SourceAuth;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.CompteService;
import ht.arca.plateforme.socle.service.PorteEntreeAgents;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Comptes des agents et attributions de rôles (SOC-01, SOC-05, SOC-07). */
@RestController
@RequestMapping("/api/utilisateurs")
public class UtilisateurControleur {

    private final CompteService service;

    private final ht.arca.plateforme.socle.service.PhotoService photos;

    private final PorteEntreeAgents porteEntree;

    public UtilisateurControleur(CompteService service, ht.arca.plateforme.socle.service.PhotoService photos,
                                 PorteEntreeAgents porteEntree) {
        this.porteEntree = porteEntree;
        this.service = service;
        this.photos = photos;
    }

    /** Recherche de comptes, page par page (100 lignes au plus), triée par nom puis prénom. */
    @GetMapping
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_LIRE')")
    public PageVue<UtilisateurVue> rechercher(@RequestParam(required = false) String q,
                                              @RequestParam(required = false) Long directionId,
                                              @RequestParam(required = false) StatutUtilisateur statut,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "25") int taille) {
        Page<Utilisateur> resultat = service.rechercher(q, directionId, statut,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), 100), Sort.by("nom", "prenom")));
        return new PageVue<>(resultat.map(UtilisateurVue::de).getContent(), resultat.getTotalElements(),
                resultat.getNumber(), resultat.getTotalPages());
    }

    /** Dit au formulaire si un compte peut encore s'ouvrir sans dossier du personnel (mise en service seulement). */
    @GetMapping("/mise-en-service")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public MiseEnService miseEnService() {
        return new MiseEnService(porteEntree.miseEnService());
    }

    public record MiseEnService(boolean sansDossierPermis) {
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_LIRE')")
    public UtilisateurDetail consulter(@PathVariable Long id) {
        Utilisateur u = service.consulter(id);
        return new UtilisateurDetail(UtilisateurVue.de(u, service.ficheTenueAilleurs(id).orElse(null)),
                service.historiqueRoles(id).stream().map(AttributionVue::de).toList(),
                photos.versions(List.of(id)).get(id), RevueRoles.de(u, service.entitesDirigees(id)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public CompteCreeVue creer(@Valid @RequestBody SaisieUtilisateur s) {
        CompteService.CompteCree cree = service.creer(s.versFiche(), s.roles() == null ? List.of()
                : s.roles().stream().map(SaisieAttribution::versService).toList());
        return new CompteCreeVue(UtilisateurVue.de(cree.utilisateur()), cree.motDePasseProvisoire());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public UtilisateurVue modifier(@PathVariable Long id, @Valid @RequestBody SaisieUtilisateur s) {
        return UtilisateurVue.de(service.modifier(id, s.versFiche(), s.version()));
    }

    /** Changement de poste par l'administrateur, même si la fiche est tenue par le dossier du personnel. */
    @PutMapping("/{id}/fonction")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public UtilisateurVue changerFonction(@PathVariable Long id, @Valid @RequestBody DemandeFonction d) {
        return UtilisateurVue.de(service.changerFonction(id, d.fonction(), d.version()),
                service.ficheTenueAilleurs(id).orElse(null));
    }

    public record DemandeFonction(
            @NotBlank(message = "La fonction est obligatoire.") @Size(max = 150, message = "150 caractères au plus.") String fonction,
            Integer version) {
    }

    @PostMapping("/{id}/mot-de-passe-provisoire")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public MotDePasseProvisoire reinitialiserMotDePasse(@PathVariable Long id) {
        return new MotDePasseProvisoire(service.reinitialiserMotDePasse(id));
    }

    @PostMapping("/{id}/deverrouillage")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public UtilisateurVue deverrouiller(@PathVariable Long id) {
        return UtilisateurVue.de(service.deverrouiller(id));
    }

    @PostMapping("/{id}/double-authentification/reinitialisation")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public UtilisateurVue reinitialiserDoubleAuthentification(@PathVariable Long id) {
        return UtilisateurVue.de(service.reinitialiserDoubleAuthentification(id));
    }

    @PostMapping("/{id}/statut")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public UtilisateurVue changerStatut(@PathVariable Long id, @Valid @RequestBody DemandeStatut d) {
        return UtilisateurVue.de(service.changerStatut(id, d.statut(), d.motif()));
    }

    /** Rôles vérifiés après une mutation : ceux qui restent sont gardés. */
    @PostMapping("/{id}/roles/revue")
    @PreAuthorize("hasAuthority('SOCLE_ROLE_ATTRIBUER')")
    public UtilisateurVue confirmerRoles(@PathVariable Long id) {
        return UtilisateurVue.de(service.confirmerRoles(id), service.ficheTenueAilleurs(id).orElse(null));
    }

    @PostMapping("/{id}/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SOCLE_ROLE_ATTRIBUER')")
    public AttributionVue attribuer(@PathVariable Long id, @Valid @RequestBody SaisieAttribution s) {
        return AttributionVue.de(service.attribuer(id, s.versService()));
    }

    @PutMapping("/{id}/roles/{attributionId}/date-fin")
    @PreAuthorize("hasAuthority('SOCLE_ROLE_ATTRIBUER')")
    public AttributionVue modifierDateFin(@PathVariable Long id, @PathVariable Long attributionId,
                                          @RequestBody DemandeDateFin d) {
        return AttributionVue.de(service.modifierDateFin(id, attributionId, d.dateFin()));
    }

    @PostMapping("/{id}/roles/{attributionId}/retrait")
    @PreAuthorize("hasAuthority('SOCLE_ROLE_ATTRIBUER')")
    public AttributionVue retirer(@PathVariable Long id, @PathVariable Long attributionId,
                                  @RequestBody(required = false) DemandeStatut d) {
        return AttributionVue.de(service.retirer(id, attributionId, d == null ? null : d.motif()));
    }

    public record SaisieUtilisateur(
            String identifiant,
            @NotBlank(message = "Le nom est obligatoire.") @Size(max = 100, message = "100 caractères au plus.") String nom,
            @NotBlank(message = "Le prénom est obligatoire.") @Size(max = 100, message = "100 caractères au plus.") String prenom,
            @Email(message = "Adresse de courriel invalide.") @Size(max = 150, message = "150 caractères au plus.") String courriel,
            @Size(max = 30, message = "30 caractères au plus.") String telephone,
            @Size(max = 150, message = "150 caractères au plus.") String fonction,
            @NotNull(message = "Le rattachement est obligatoire.") Long directionId,
            @Valid List<SaisieAttribution> roles,
            Integer version) {

        CompteService.Fiche versFiche() {
            return new CompteService.Fiche(identifiant, nom, prenom, courriel, telephone, fonction, directionId);
        }
    }

    public record SaisieAttribution(
            @NotNull(message = "Le rôle est obligatoire.") Long roleId,
            Long directionId,
            Boolean inclutSousDirections,
            LocalDate dateDebut,
            LocalDate dateFin,
            @Size(max = 255, message = "255 caractères au plus.") String motif) {

        CompteService.SaisieAttribution versService() {
            return new CompteService.SaisieAttribution(roleId, directionId, inclutSousDirections, dateDebut, dateFin, motif);
        }
    }

    public record DemandeStatut(StatutUtilisateur statut, @Size(max = 255) String motif) {
    }

    public record DemandeDateFin(LocalDate dateFin) {
    }

    public record MotDePasseProvisoire(String motDePasseProvisoire) {
    }

    public record CompteCreeVue(UtilisateurVue utilisateur, String motDePasseProvisoire) {
    }

    public record PageVue<T>(List<T> elements, long total, int page, int pages) {
    }

    /** photoVersion : vide sans photo ; sinon à ajouter à l'adresse de la photo (?v=…). */
    public record UtilisateurDetail(UtilisateurVue utilisateur, List<AttributionVue> roles, Long photoVersion,
                                    RevueRoles revue) {
    }

    /** Mutation dont les rôles restent à vérifier : date, entité quittée, entités encore dirigées. */
    public record RevueRoles(Instant depuis, String ancienneDirection, List<String> entitesDirigees) {
        static RevueRoles de(Utilisateur u, List<String> entitesDirigees) {
            return u.getRolesARevoirDepuis() == null ? null : new RevueRoles(u.getRolesARevoirDepuis(),
                    u.getAncienneDirection() == null ? null : u.getAncienneDirection().getLibelle(), entitesDirigees);
        }
    }

    public record UtilisateurVue(Long id, String identifiant, SourceAuth sourceAuth, String nom, String prenom,
                                 String courriel, String telephone, String fonction, Long directionId,
                                 String directionLibelle, StatutUtilisateur statut, boolean doitChangerMotDePasse,
                                 boolean verrouille, boolean doubleAuthentification, Instant derniereConnexion,
                                 int version, String dossierPersonnel) {
        static UtilisateurVue de(Utilisateur u) {
            return de(u, null);
        }

        /** {@code dossierPersonnel} : matricule du dossier RH qui tient la fiche, ou null. */
        static UtilisateurVue de(Utilisateur u, String dossierPersonnel) {
            return new UtilisateurVue(u.getId(), u.getIdentifiant(), u.getSourceAuth(), u.getNom(), u.getPrenom(),
                    u.getCourriel(), u.getTelephone(), u.getFonction(),
                    u.getDirection() == null ? null : u.getDirection().getId(),
                    u.getDirection() == null ? null : u.getDirection().getLibelle(),
                    u.getStatut(), u.isDoitChangerMotDePasse(), u.estVerrouille(Instant.now()), u.isTotpActif(),
                    u.getDerniereConnexion(), u.getVersion(), dossierPersonnel);
        }
    }

    public record AttributionVue(Long id, Long roleId, String roleCode, String roleLibelle, Long directionId,
                                 String directionLibelle, boolean inclutSousDirections, LocalDate dateDebut,
                                 LocalDate dateFin, String motif, boolean retiree) {
        static AttributionVue de(AttributionRole a) {
            return new AttributionVue(a.getId(), a.getRole().getId(), a.getRole().getCode(), a.getRole().getLibelle(),
                    a.getDirection() == null ? null : a.getDirection().getId(),
                    a.getDirection() == null ? null : a.getDirection().getLibelle(),
                    a.isInclutSousDirections(), a.getDateDebut(), a.getDateFin(), a.getMotif(), a.estRetiree());
        }
    }
}
