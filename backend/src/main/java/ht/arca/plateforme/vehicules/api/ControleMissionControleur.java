package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.api.ReponseFichier.FichierVue;
import ht.arca.plateforme.vehicules.domaine.ConstatControle;
import ht.arca.plateforme.vehicules.domaine.ControleMission;
import ht.arca.plateforme.vehicules.domaine.EtatPoint;
import ht.arca.plateforme.vehicules.domaine.MomentControle;
import ht.arca.plateforme.vehicules.domaine.PointControle;
import ht.arca.plateforme.vehicules.service.ControleMissionService;
import ht.arca.plateforme.vehicules.service.DemandeVehiculeService;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import ht.arca.plateforme.vehicules.service.SaisieControle;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** État du véhicule au départ et au retour d'une mission. Le contrôle du retour part avec le retour lui-même. */
@RestController
@RequestMapping("/api/vehicules")
public class ControleMissionControleur {

    private final ControleMissionService service;
    private final DemandeVehiculeService demandes;
    private final NomsVehicules noms;

    public ControleMissionControleur(ControleMissionService service, DemandeVehiculeService demandes, NomsVehicules noms) {
        this.service = service;
        this.demandes = demandes;
        this.noms = noms;
    }

    @GetMapping("/demandes/{id}/controles")
    public List<ControleVue> lister(@PathVariable Long id) {
        return service.deLaDemande(id).stream().map(this::vue).toList();
    }

    @GetMapping("/parc/{id}/controles")
    public List<ControleVue> duVehicule(@PathVariable Long id) {
        return service.duVehicule(id).stream().map(this::vue).toList();
    }

    /** Avant le départ ; la réponse donne tous les contrôles de la mission. */
    @PostMapping("/demandes/{id}/controle-depart")
    @ResponseStatus(HttpStatus.CREATED)
    public List<ControleVue> controler(@PathVariable Long id, @RequestBody SaisieControle s) {
        demandes.controlerDepart(id, s);
        return lister(id);
    }

    @PostMapping(path = "/demandes/{id}/controles/{controleId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindre(@PathVariable Long id, @PathVariable Long controleId, @RequestPart("fichier") MultipartFile fichier)
            throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(service.joindre(id, controleId, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    @GetMapping("/demandes/{id}/controles/{controleId}/photos/{photoId}")
    public ResponseEntity<Resource> ouvrir(@PathVariable Long id, @PathVariable Long controleId, @PathVariable Long photoId) {
        ControleMissionService.Fichier f = service.ouvrir(id, controleId, photoId);
        return ReponseFichier.de(f.photo(), f.contenu());
    }

    @DeleteMapping("/demandes/{id}/controles/{controleId}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable Long id, @PathVariable Long controleId, @PathVariable Long photoId) {
        service.retirer(id, controleId, photoId);
    }

    private ControleVue vue(ControleMissionService.Detail d) {
        ControleMission c = d.controle();
        return new ControleVue(c.getId(), c.getDemandeId(), d.destination(), c.getVehiculeId(), c.getMoment(), c.getFaitLe(),
                noms.compte(c.getCreePar()), c.getJauge(), d.apresDepart(), d.photosOuvertes(),
                c.getConstats().stream().map(x -> vue(x, d.nouveaux())).toList(), d.photos().stream().map(FichierVue::de).toList());
    }

    private static PointVue vue(ConstatControle x, List<PointControle> nouveaux) {
        return new PointVue(x.getPoint(), x.getEtat(), x.getRemarque(), nouveaux.contains(x.getPoint()));
    }

    /** {@code nouveau} : bon au départ, à signaler au retour. */
    public record PointVue(PointControle point, EtatPoint etat, String remarque, boolean nouveau) {
    }

    public record ControleVue(Long id, Long demandeId, String destination, Long vehiculeId, MomentControle moment, Instant faitLe,
                              String auteur, int jauge, boolean apresDepart, boolean photosOuvertes, List<PointVue> points,
                              List<FichierVue> photos) {
    }
}
