package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.domaine.IntitulePoste;
import ht.arca.plateforme.rh.domaine.PostePrevu;
import ht.arca.plateforme.rh.service.PermissionsRh;
import ht.arca.plateforme.rh.service.PostesService;
import ht.arca.plateforme.rh.service.PostesService.Liberation;
import ht.arca.plateforme.rh.service.PostesService.Ligne;
import ht.arca.plateforme.rh.service.PostesService.Occupant;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tableau des postes prévus, occupés et vacants, et liste des postes vacants ouverte à tout le personnel. */
@RestController
@RequestMapping("/api/rh/postes")
public class PosteControleur {

    private final PostesService postes;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;

    public PosteControleur(PostesService postes, DirectionDepot directions, CloisonnementService cloisonnement) {
        this.postes = postes;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
    }

    /**
     * {@code agentId} (lien vers le dossier) et la date d'une retraite, qui révèle l'âge, ne vont qu'à ceux qui lisent
     * les dossiers (RG-20) ; les autres voient seulement que la place se libère.
     */
    public record OccupantVue(Long agentId, String nom, boolean bientotLibre, LocalDate libreLe, Liberation raison) {
    }

    /** {@code id} vide : poste inscrit dans des dossiers sans être prévu. */
    public record LigneVue(Long id, Long directionId, String direction, String intitule, List<String> autresIntitules,
                           String categorie, String profil, int prevus, int occupes, int vacants, int bientotLibres,
                           int demandes, List<OccupantVue> occupants, Integer version) {
    }

    public record SansPosteVue(Long agentId, String nom) {
    }

    public record TableauVue(List<LigneVue> lignes, List<SansPosteVue> sansPoste) {
    }

    public record VacantVue(String direction, String intitule, String categorie, String profil, int vacants) {
    }

    public record SaisiePoste(Long directionId, String intitule, List<String> autresIntitules, String categorie,
                              String profil, Integer nombre, Integer version) {
        PostesService.Saisie saisie() {
            return new PostesService.Saisie(directionId, intitule, autresIntitules, categorie, profil, nombre);
        }
    }

    public record Cree(Long id) {
    }

    public record Reprise(int ajoutes) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('RH_POSTE_CONSULTER')")
    public TableauVue tableau() {
        Perimetre dossiers = cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE);
        Map<Long, String> noms = noms();
        PostesService.Tableau t = postes.tableau();
        return new TableauVue(t.lignes().stream().map(l -> vue(l, noms, dossiers.couvre(l.directionId()))).toList(),
                t.sansPoste().stream().filter(a -> dossiers.couvre(a.getDirectionId()))
                        .map(a -> new SansPosteVue(a.getId(), a.getNomComplet())).toList());
    }

    /** Postes vacants, pour tout agent connecté (décret du 17 mai 2005, art. 34) : aucun nom. */
    @GetMapping("/vacants")
    public List<VacantVue> vacants() {
        Map<Long, String> noms = noms();
        return postes.vacants().stream().map(l -> new VacantVue(noms.get(l.directionId()), l.intitule(),
                l.poste().getCategorie(), l.poste().getProfil(), l.vacants())).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('RH_POSTE_GERER')")
    @ResponseStatus(HttpStatus.CREATED)
    public Cree creer(@RequestBody SaisiePoste s) {
        return new Cree(postes.creer(s.saisie()).getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('RH_POSTE_GERER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void modifier(@PathVariable Long id, @RequestBody SaisiePoste s) {
        postes.modifier(id, s.saisie(), s.version());
    }

    /** Seul le DRH supprime dans le module RH (Orelus, 11 déc.). */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('RH_POSTE_GERER') and hasAuthority('RH_DOSSIER_SUPPRIMER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        postes.supprimer(id);
    }

    /** Ajoute au tableau les postes inscrits dans les dossiers et pas encore prévus. */
    @PostMapping("/reprise")
    @PreAuthorize("hasAuthority('RH_POSTE_GERER')")
    public Reprise reprendre() {
        return new Reprise(postes.reprendre());
    }

    private Map<Long, String> noms() {
        return directions.findAll().stream().collect(Collectors.toMap(Direction::getId, Direction::getLibelle));
    }

    private static LigneVue vue(Ligne l, Map<Long, String> noms, boolean litDossiers) {
        PostePrevu p = l.poste();
        String cle = IntitulePoste.cle(l.intitule());
        return new LigneVue(p == null ? null : p.getId(), l.directionId(), noms.get(l.directionId()), l.intitule(),
                p == null ? List.of() : p.getIntitules().stream().filter(i -> !i.cle().equals(cle))
                        .map(IntitulePoste::intitule).sorted().toList(),
                p == null ? null : p.getCategorie(), p == null ? null : p.getProfil(), l.prevus(), l.occupes(),
                l.vacants(), l.bientotLibres(), l.demandes(),
                l.occupants().stream().map(o -> vue(o, litDossiers)).toList(), p == null ? null : p.getVersion());
    }

    private static OccupantVue vue(Occupant o, boolean litDossiers) {
        boolean dateVisible = litDossiers || o.raison() == Liberation.DEPART;
        return new OccupantVue(litDossiers ? o.agent().getId() : null, o.agent().getNomComplet(), o.libreLe() != null,
                dateVisible ? o.libreLe() : null, litDossiers ? o.raison() : null);
    }
}
