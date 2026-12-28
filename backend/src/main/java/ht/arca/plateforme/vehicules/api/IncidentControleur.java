package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.api.ReponseFichier.FichierVue;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AssuranceIncident;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.IncidentVehicule;
import ht.arca.plateforme.vehicules.domaine.PhotoIncident;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutReparation;
import ht.arca.plateforme.vehicules.domaine.TypeIncident;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import ht.arca.plateforme.vehicules.service.IncidentService;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Accidents et pannes des véhicules ; les droits sont contrôlés par {@link IncidentService}. */
@RestController
@RequestMapping("/api/vehicules")
public class IncidentControleur {

    private final IncidentService service;
    private final VehiculeDepot vehicules;
    private final EntretienVehiculeDepot entretiens;
    private final DemandeReparationDepot demandes;
    private final NomsVehicules noms;

    public IncidentControleur(IncidentService service, VehiculeDepot vehicules, EntretienVehiculeDepot entretiens,
                              DemandeReparationDepot demandes, NomsVehicules noms) {
        this.service = service;
        this.vehicules = vehicules;
        this.entretiens = entretiens;
        this.demandes = demandes;
        this.noms = noms;
    }

    @GetMapping("/incidents")
    public List<IncidentVue> lister(@RequestParam(required = false) Long vehiculeId) {
        return vues(service.lister(vehiculeId));
    }

    @GetMapping("/mes-incidents")
    public List<IncidentVue> miens() {
        return vues(service.miens());
    }

    /** Ouvert à ceux qui utilisent le véhicule, comme les signalements. */
    @PostMapping("/parc/{id}/incidents")
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentVue declarer(@PathVariable Long id, @RequestBody IncidentService.SaisieIncident s) {
        return vue(service.declarer(id, s));
    }

    @PutMapping("/incidents/{id}")
    public IncidentVue modifier(@PathVariable Long id, @RequestBody IncidentService.SaisieIncident s) {
        return vue(service.modifier(id, s));
    }

    @PutMapping("/incidents/{id}/suivi")
    public IncidentVue suivre(@PathVariable Long id, @RequestBody IncidentService.SaisieSuivi s) {
        return vue(service.suivre(id, s));
    }

    @PostMapping("/incidents/{id}/cloture")
    public IncidentVue clore(@PathVariable Long id, @RequestBody VehiculeControleur.SaisieSuite s) {
        return vue(service.clore(id, s.suite()));
    }

    @PostMapping("/incidents/{id}/reouverture")
    public IncidentVue rouvrir(@PathVariable Long id) {
        return vue(service.rouvrir(id));
    }

    @DeleteMapping("/incidents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        service.supprimer(id);
    }

    @PostMapping(path = "/incidents/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindre(@PathVariable Long id, @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(service.joindre(id, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    @GetMapping("/incidents/{id}/photos/{photoId}")
    public ResponseEntity<Resource> ouvrir(@PathVariable Long id, @PathVariable Long photoId) {
        IncidentService.Fichier f = service.ouvrir(id, photoId);
        return ReponseFichier.de(f.photo(), f.contenu());
    }

    @DeleteMapping("/incidents/{id}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerPhoto(@PathVariable Long id, @PathVariable Long photoId) {
        service.retirerPhoto(id, photoId);
    }

    private IncidentVue vue(IncidentVehicule i) {
        return vues(List.of(i)).getFirst();
    }

    /** Dossiers prêts à afficher ; véhicules, réparations et photos sont lus en une fois pour toute la liste. */
    private List<IncidentVue> vues(List<IncidentVehicule> liste) {
        Map<Long, Vehicule> parId = vehicules.findAllById(liste.stream().map(IncidentVehicule::getVehiculeId).distinct().toList()).stream()
                .collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        Map<Long, EntretienVehicule> reparations = entretiens.findAllById(
                        liste.stream().map(IncidentVehicule::getEntretienId).filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(EntretienVehicule::getId, Function.identity()));
        Map<Long, List<FichierVue>> photos = service.photos(liste.stream().map(IncidentVehicule::getId).toList()).stream()
                .collect(Collectors.groupingBy(PhotoIncident::getIncidentId, Collectors.mapping(FichierVue::de, Collectors.toList())));
        // La dernière demande compte : une première, refusée, peut être suivie d'une autre.
        Map<Long, DemandeReparation> liees = demandes.findByIncidentIdInOrderById(liste.stream().map(IncidentVehicule::getId).toList()).stream()
                .collect(Collectors.toMap(DemandeReparation::getIncidentId, Function.identity(), (a, b) -> b));
        return liste.stream().map(i -> {
            DemandeReparation d = liees.get(i.getId());
            EntretienVehicule r = i.getEntretienId() == null ? null : reparations.get(i.getEntretienId());
            BigDecimal cout = r == null || r.getCout() == null ? i.getCout()
                    : i.getCout() == null ? r.getCout() : i.getCout().add(r.getCout());
            return new IncidentVue(i.getId(), i.getVehiculeId(), parId.get(i.getVehiculeId()).getLibelle(), i.getType(), i.getDate(), i.getLieu(),
                    i.getConducteurId(), i.getConducteurNom(), i.getConducteurNom() != null ? i.getConducteurNom() : noms.agent(i.getConducteurId()),
                    i.getCirconstances(), i.getDegats(), i.getTiers(), i.getAssurance(), i.getDeclareeLe(), i.getReferenceAssurance(),
                    i.getIndemnite(), i.getCout(), r == null ? null
                    : new ReparationVue(r.getId(), r.getStatut(), r.getDateDebut(), r.getDateFin(), r.getGarage(), r.getTravaux(), r.getCout()),
                    cout, i.getSuite(), i.getClosLe(), noms.compte(i.getCreePar()), photos.getOrDefault(i.getId(), List.of()),
                    d == null ? null : new DemandeLiee(d.getId(), d.getStatut()), i.getVersion());
        }).toList();
    }

    public record ReparationVue(Long id, StatutEntretien statut, LocalDate dateDebut, LocalDate dateFin, String garage, String travaux,
                                BigDecimal cout) {
    }

    public record DemandeLiee(Long id, StatutReparation statut) {
    }

    /** {@code conducteurNom} : saisi à la main ; {@code conducteur} : nom à afficher. {@code coutTotal} : frais et réparation. */
    public record IncidentVue(Long id, Long vehiculeId, String vehicule, TypeIncident type, LocalDate date, String lieu,
                              Long conducteurId, String conducteurNom, String conducteur, String circonstances, String degats, String tiers,
                              AssuranceIncident assurance, LocalDate declareeLe, String referenceAssurance, BigDecimal indemnite,
                              BigDecimal cout, ReparationVue reparation, BigDecimal coutTotal, String suite, LocalDate closLe,
                              String auteur, List<FichierVue> photos, DemandeLiee demande, int version) {
    }
}
