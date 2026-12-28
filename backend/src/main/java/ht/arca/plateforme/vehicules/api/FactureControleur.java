package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.api.ReponseFichier.FichierVue;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import ht.arca.plateforme.vehicules.service.ConservationFactures;
import ht.arca.plateforme.vehicules.service.FactureService;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Factures des achats et des réparations du parc ; celle d'une réparation s'ajoute sur sa demande. */
@RestController
@RequestMapping("/api/vehicules/factures")
public class FactureControleur {

    private final FactureService service;
    private final ConservationFactures conservation;

    public FactureControleur(FactureService service, ConservationFactures conservation) {
        this.service = service;
        this.conservation = conservation;
    }

    /** Achats d'une période, avec leurs factures ; {@code vehiculeId} pour un seul véhicule. */
    @GetMapping
    public List<AchatVue> lister(@RequestParam LocalDate du, @RequestParam LocalDate au, @RequestParam(required = false) Long vehiculeId) {
        return service.achats(du, au, vehiculeId).stream()
                .map(a -> new AchatVue(a.nature(), a.objetId(), a.date(), a.vehiculeId(), a.pour(), a.objet(), a.fournisseur(), a.numero(),
                        a.montant(), a.factures().stream().map(f -> FichierVue.de(f, conservation.retirable(f))).toList())).toList();
    }

    /** Ajoute une facture (JPEG, PNG ou PDF). */
    @PostMapping(path = "/{nature}/{objetId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindre(@PathVariable NatureAchat nature, @PathVariable Long objetId, @RequestPart("fichier") MultipartFile fichier)
            throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(service.joindre(nature, objetId, fichier.getOriginalFilename(), fichier.getContentType(), in), true);
        }
    }

    /** Affiche ou télécharge une facture. */
    @GetMapping("/{nature}/{objetId}/{id}")
    public ResponseEntity<Resource> ouvrir(@PathVariable NatureAchat nature, @PathVariable Long objetId, @PathVariable Long id) {
        FactureService.Fichier f = service.ouvrir(nature, objetId, id);
        return ReponseFichier.de(f.infos(), f.contenu());
    }

    /** Retire une facture ajoutée aujourd'hui. */
    @DeleteMapping("/{nature}/{objetId}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable NatureAchat nature, @PathVariable Long objetId, @PathVariable Long id) {
        service.retirer(nature, objetId, id);
    }

    /** Une ligne de la page Factures. */
    public record AchatVue(NatureAchat nature, Long objetId, LocalDate date, Long vehiculeId, String pour, String objet, String fournisseur,
                           String numero, BigDecimal montant, List<FichierVue> factures) {
    }
}
