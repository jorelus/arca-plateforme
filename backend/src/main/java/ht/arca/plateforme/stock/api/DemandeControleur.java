package ht.arca.plateforme.stock.api;

import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Demande;
import ht.arca.plateforme.stock.domaine.EtapeDemande;
import ht.arca.plateforme.stock.domaine.LigneDemande;
import ht.arca.plateforme.stock.domaine.NatureEtape;
import ht.arca.plateforme.stock.domaine.StatutDemande;
import ht.arca.plateforme.stock.service.DemandeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Sort;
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

/** Demandes de fournitures (STK-03, D-31). Chaque action est revérifiée par le service. */
@RestController
@RequestMapping("/api/stock/demandes")
public class DemandeControleur {

    private static final String ACCES = "hasAnyAuthority('STOCK_DEMANDE_CREER', 'STOCK_DEMANDE_VALIDER_SERVICE', "
            + "'STOCK_DEMANDE_VALIDER_DIRECTION', 'STOCK_GERER', 'STOCK_CONSULTER')";

    private final DemandeService service;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;

    public DemandeControleur(DemandeService service, DirectionDepot directions, UtilisateurDepot utilisateurs) {
        this.service = service;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
    }

    /** Les demandes de la vue choisie, page par page. */
    @GetMapping
    @PreAuthorize(ACCES)
    public PageVue<DemandeResume> lister(@RequestParam(defaultValue = "TOUTES") DemandeService.Vue vue,
                                         @RequestParam(required = false) List<StatutDemande> statut,
                                         @RequestParam(required = false) Long directionId,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "25") int taille) {
        var resultat = service.lister(vue, statut, directionId, PageVue.requete(page, taille, Sort.unsorted()));
        Noms noms = noms(resultat.getContent(), false);
        return PageVue.de(resultat, d -> DemandeResume.de(d, noms));
    }

    @GetMapping("/{id}")
    @PreAuthorize(ACCES)
    public DemandeDetail consulter(@PathVariable Long id) {
        return detail(service.consulter(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_DEMANDE_CREER')")
    public DemandeDetail soumettre(@Valid @RequestBody SaisieDemande s) {
        return detail(service.soumettre(new DemandeService.Saisie(s.directionId(), s.magasinId(), s.objet(),
                s.lignes().stream().map(l -> new DemandeService.Ligne(l.articleId(), l.quantite())).toList())));
    }

    @PostMapping("/{id}/validation")
    @PreAuthorize("hasAnyAuthority('STOCK_DEMANDE_VALIDER_SERVICE', 'STOCK_DEMANDE_VALIDER_DIRECTION')")
    public DemandeDetail valider(@PathVariable Long id, @RequestBody(required = false) Commentaire c) {
        return detail(service.valider(id, c == null ? null : c.texte()));
    }

    @PostMapping("/{id}/refus")
    @PreAuthorize("hasAnyAuthority('STOCK_DEMANDE_VALIDER_SERVICE', 'STOCK_DEMANDE_VALIDER_DIRECTION')")
    public DemandeDetail refuser(@PathVariable Long id, @RequestBody Commentaire c) {
        return detail(service.refuser(id, c.texte()));
    }

    @PostMapping("/{id}/annulation")
    @PreAuthorize("hasAuthority('STOCK_DEMANDE_CREER')")
    public DemandeDetail annuler(@PathVariable Long id, @RequestBody(required = false) Commentaire c) {
        return detail(service.annuler(id, c == null ? null : c.texte()));
    }

    @PostMapping("/{id}/service")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public DemandeDetail servir(@PathVariable Long id, @Valid @RequestBody SaisieService s) {
        return detail(service.servir(id, s.lignes().stream()
                .map(l -> new DemandeService.LigneServie(l.ligneId(), l.quantite())).toList()));
    }

    @PostMapping("/{id}/cloture")
    @PreAuthorize("hasAuthority('STOCK_GERER')")
    public DemandeDetail cloturer(@PathVariable Long id, @RequestBody Commentaire c) {
        return detail(service.cloturer(id, c.texte()));
    }

    // Vues --------------------------------------------------------------------------------------

    public record SaisieLigne(@NotNull(message = "L'article est obligatoire.") Long articleId,
                              @NotNull(message = "La quantité est obligatoire.")
                              @Positive(message = "La quantité doit être positive.") Integer quantite) {
    }

    public record SaisieDemande(Long directionId, Long magasinId,
                                @Size(max = 500, message = "500 caractères au plus.") String objet,
                                @NotEmpty(message = "Ajoutez au moins un article.") List<@Valid SaisieLigne> lignes) {
    }

    public record SaisieLigneServie(@NotNull Long ligneId,
                                    @NotNull @PositiveOrZero(message = "La quantité ne peut pas être négative.") Integer quantite) {
    }

    public record SaisieService(@NotEmpty(message = "Indiquez les quantités servies.") List<@Valid SaisieLigneServie> lignes) {
    }

    public record Commentaire(@Size(max = 500, message = "500 caractères au plus.") String texte) {
    }

    public record DemandeResume(Long id, Long directionId, String direction, Long demandeurId, String demandeur,
                                Long magasinId, String objet, StatutDemande statut, Instant soumiseLe,
                                int nombreArticles) {
        static DemandeResume de(Demande d, Noms n) {
            return new DemandeResume(d.getId(), d.getDirectionId(), n.direction(d.getDirectionId()), d.getDemandeurId(),
                    n.agent(d.getDemandeurId()), d.getMagasin().getId(), d.getObjet(), d.getStatut(), d.getSoumiseLe(),
                    d.getLignes().size());
        }
    }

    public record LigneVue(Long id, Long articleId, String code, String libelle, String unite, int quantiteDemandee,
                           int quantiteServie, int reste) {
        static LigneVue de(LigneDemande l) {
            return new LigneVue(l.getId(), l.getArticle().getId(), l.getArticle().getCode(), l.getArticle().getLibelle(),
                    l.getArticle().getUnite(), l.getQuantiteDemandee(), l.getQuantiteServie(), l.getReste());
        }
    }

    public record EtapeVue(Long id, NatureEtape nature, Long auteurId, String auteur, Instant date, String commentaire) {
        static EtapeVue de(EtapeDemande e, Noms n) {
            return new EtapeVue(e.getId(), e.getNature(), e.getAuteurId(), n.agent(e.getAuteurId()), e.getDate(), e.getCommentaire());
        }
    }

    public record DemandeDetail(DemandeResume demande, String magasin, List<LigneVue> lignes, List<EtapeVue> etapes,
                                DemandeService.Actions actions) {
    }

    /** Le détail d'une demande : lignes, étapes et actions permises à l'agent connecté. */
    private DemandeDetail detail(Demande d) {
        Noms n = noms(List.of(d), true);
        return new DemandeDetail(DemandeResume.de(d, n), d.getMagasin().getLibelle(),
                d.getLignes().stream().map(LigneVue::de).toList(),
                d.getEtapes().stream().map(e -> EtapeVue.de(e, n)).toList(),
                service.actions(d));
    }

    /** Noms des agents et des services à afficher, chargés en une fois. */
    record Noms(Map<Long, String> agents, Map<Long, String> directions) {
        String agent(Long id) { return agents.getOrDefault(id, "—"); }
        String direction(Long id) { return directions.getOrDefault(id, "—"); }
    }

    /** Charge en une fois les noms des agents et des entités cités dans la liste. */
    private Noms noms(List<Demande> liste, boolean avecEtapes) {
        Set<Long> agents = new HashSet<>();
        Set<Long> dirs = new HashSet<>();
        for (Demande d : liste) {
            agents.add(d.getDemandeurId());
            if (avecEtapes) {
                d.getEtapes().forEach(e -> agents.add(e.getAuteurId()));
            }
            dirs.add(d.getDirectionId());
        }
        Map<Long, String> a = new HashMap<>();
        utilisateurs.findAllById(agents).forEach((Utilisateur u) -> a.put(u.getId(), u.getNomComplet()));
        Map<Long, String> dm = new HashMap<>();
        directions.findAllById(dirs).forEach((Direction x) -> dm.put(x.getId(), x.getLibelle()));
        return new Noms(a, dm);
    }
}
