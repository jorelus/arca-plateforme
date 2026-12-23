package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.TypeVehicule;
import ht.arca.plateforme.vehicules.service.CoutsVehicules;
import ht.arca.plateforme.vehicules.service.FiltreRapport;
import ht.arca.plateforme.vehicules.service.RapportVehicules;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Rapport du parc sur une période : véhicules, bons et carburant, à l'écran ou en Excel. */
@RestController
@RequestMapping("/api/vehicules")
public class RapportVehiculesControleur {

    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RapportVehicules service;
    private final CoutsVehicules couts;

    public RapportVehiculesControleur(RapportVehicules service, CoutsVehicules couts) {
        this.service = service;
        this.couts = couts;
    }

    /** Coût d'un véhicule, année par année. */
    @GetMapping("/parc/{id}/couts")
    public List<CoutsVehicules.Annee> couts(@PathVariable Long id) {
        return couts.parAnnee(id);
    }

    /** Filtres facultatifs, lus dans l'adresse. */
    public record FiltreDemande(Long vehicule, TypeVehicule type, Long direction, Long chauffeur, Carburant carburant) {

        FiltreRapport filtre() {
            return new FiltreRapport(vehicule, type, direction, chauffeur, carburant);
        }
    }

    @GetMapping("/rapport/chauffeurs")
    public List<RapportVehicules.Chauffeur> chauffeurs() {
        return service.chauffeurs();
    }

    @GetMapping("/rapport")
    public RapportVehicules.Rapport rapport(@RequestParam LocalDate du, @RequestParam LocalDate au, FiltreDemande filtre) {
        return service.rapport(du, au, filtre.filtre());
    }

    @GetMapping("/rapport/excel")
    public ResponseEntity<byte[]> excel(@RequestParam LocalDate du, @RequestParam LocalDate au, FiltreDemande filtre) {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("rapport-vehicules-" + du + "-" + au + ".xlsx").build().toString())
                .body(service.classeur(du, au, filtre.filtre()));
    }
}
