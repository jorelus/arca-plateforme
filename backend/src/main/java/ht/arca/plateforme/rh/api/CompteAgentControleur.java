package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.service.DepartService;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.PhotoAgentService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.CompteService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ouverture du compte d'un agent par l'administrateur, à partir de son dossier du personnel
 * (Orelus, 14 déc. : la fiche se saisit une seule fois, dans le dossier RH).
 */
@RestController
@RequestMapping("/api/rh/comptes")
public class CompteAgentControleur {

    private static final String GERER_COMPTES = "hasAuthority('SOCLE_UTILISATEUR_GERER')";

    private final DossierService dossiers;
    private final DirectionDepot directions;
    private final PhotoAgentService photos;
    private final DepartService departs;

    public CompteAgentControleur(DossierService dossiers, DirectionDepot directions, PhotoAgentService photos,
                                 DepartService departs) {
        this.departs = departs;
        this.photos = photos;
        this.dossiers = dossiers;
        this.directions = directions;
    }

    @GetMapping("/agents-sans-compte")
    @PreAuthorize(GERER_COMPTES)
    public List<AgentSansCompte> agentsSansCompte(@RequestParam(required = false) String q) {
        Map<Long, String> noms = new HashMap<>();
        directions.findAll().forEach((Direction d) -> noms.put(d.getId(), d.getLibelle()));
        return dossiers.agentsSansCompte(q).stream().map(a -> AgentSansCompte.de(a, noms)).toList();
    }

    /** Agents partis dont le compte est encore ouvert : nom et date seulement (RG-20). */
    @GetMapping("/a-desactiver")
    @PreAuthorize(GERER_COMPTES)
    public List<CompteADesactiver> comptesADesactiver() {
        return departs.comptesADesactiver().stream().map(a -> new CompteADesactiver(a.getUtilisateurId(),
                a.getNomComplet(), a.getDateDepart())).toList();
    }

    public record CompteADesactiver(Long utilisateurId, String nom, LocalDate dateDepart) {
    }

    @PostMapping("/agents/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER_COMPTES)
    public CompteOuvert ouvrir(@PathVariable Long id, @Valid @RequestBody SaisieIdentifiant s) {
        CompteService.CompteCree c = dossiers.creerCompte(id, s.identifiant());
        photos.recopierVersCompte(id);
        return new CompteOuvert(c.utilisateur().getId(), c.utilisateur().getIdentifiant(), c.motDePasseProvisoire());
    }

    /** Ce qu'il faut pour ouvrir le compte, rien d'autre du dossier (RG-20). */
    public record AgentSansCompte(Long id, String matricule, String nom, String prenom, String poste, Long directionId,
                                  String direction, String courriel, String telephone) {
        static AgentSansCompte de(Agent a, Map<Long, String> noms) {
            return new AgentSansCompte(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), a.getPoste(),
                    a.getDirectionId(), noms.get(a.getDirectionId()), a.getCourriel(), a.getTelephone());
        }
    }

    public record SaisieIdentifiant(@NotBlank(message = "L'identifiant est obligatoire.") String identifiant) {
    }

    public record CompteOuvert(Long utilisateurId, String identifiant, String motDePasseProvisoire) {
    }
}
