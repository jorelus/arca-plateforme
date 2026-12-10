package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.service.EtiquetteService;
import ht.arca.plateforme.patrimoine.service.ImportInventaireService;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Import des inventaires Excel (INF-10, D-23) et étiquettes QR (INF-09, D-24). */
@RestController
@RequestMapping("/api/patrimoine")
public class ImportEtiquetteControleur {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ImportInventaireService imports;
    private final EtiquetteService etiquettes;

    public ImportEtiquetteControleur(ImportInventaireService imports, EtiquetteService etiquettes) {
        this.imports = imports;
        this.etiquettes = etiquettes;
    }

    /** Vérifie (simulation = true, par défaut) ou importe un classeur ; tout ou rien. */
    @PostMapping(value = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ParametresPatrimoineControleur.GERER)
    public ImportInventaireService.Rapport importer(@RequestPart("fichier") MultipartFile fichier,
                                                    @RequestParam(defaultValue = "true") boolean simulation) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return imports.importer(in, simulation);
        }
    }

    @GetMapping("/imports/modele")
    @PreAuthorize(ParametresPatrimoineControleur.GERER)
    public ResponseEntity<byte[]> modele() {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("modele-inventaire.xlsx").build().toString())
                .body(imports.modele());
    }

    @GetMapping(value = "/biens/{id}/qr", produces = "image/svg+xml")
    @PreAuthorize(ParametresPatrimoineControleur.LIRE)
    public String qr(@PathVariable Long id) {
        return etiquettes.qr(id);
    }

    /** Planche d'étiquettes à imprimer : un code QR en SVG par bien. */
    @PostMapping("/etiquettes")
    @PreAuthorize(ParametresPatrimoineControleur.GERER)
    public List<EtiquetteService.Etiquette> etiquettes(@RequestBody Selection s) {
        return etiquettes.planche(s.biens());
    }

    public record Selection(List<Long> biens) {
    }
}
