package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.service.RapportVehicules;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Rapport du parc sur une période : véhicules, bons et carburant, à l'écran ou en Excel. */
@RestController
@RequestMapping("/api/vehicules/rapport")
public class RapportVehiculesControleur {

    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RapportVehicules service;

    public RapportVehiculesControleur(RapportVehicules service) {
        this.service = service;
    }

    @GetMapping
    public RapportVehicules.Rapport rapport(@RequestParam LocalDate du, @RequestParam LocalDate au) {
        return service.rapport(du, au);
    }

    @GetMapping("/excel")
    public ResponseEntity<byte[]> excel(@RequestParam LocalDate du, @RequestParam LocalDate au) {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("rapport-vehicules-" + du + "-" + au + ".xlsx").build().toString())
                .body(service.classeur(du, au));
    }
}
