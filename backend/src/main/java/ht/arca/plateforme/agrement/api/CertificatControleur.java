package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.domaine.Certificat;
import ht.arca.plateforme.agrement.domaine.Impression;
import ht.arca.plateforme.agrement.domaine.NatureImpression;
import ht.arca.plateforme.agrement.domaine.StatutCertificat;
import ht.arca.plateforme.agrement.service.CertificatService;
import ht.arca.plateforme.agrement.service.PermissionsAgrement;
import ht.arca.plateforme.agrement.service.RegistreExport;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Certificats et registre (CER-04, CER-07 à CER-09). La génération et la réimpression renvoient
 * directement le PDF : il n'existe pas de lien de téléchargement, si bien que chaque exemplaire
 * remis correspond à une impression inscrite au registre (avec son motif pour un duplicata).
 */
@RestController
@RequestMapping("/api/agrement/certificats")
public class CertificatControleur {

    private static final String LIRE = "hasAnyAuthority('AGREMENT_REGISTRE_CONSULTER', 'AGREMENT_COMPAGNIE_GERER', "
            + "'AGREMENT_CERTIFICAT_GENERER')";

    private final CertificatService service;
    private final RegistreExport export;
    private final Clock horloge;

    public CertificatControleur(CertificatService service, RegistreExport export, Clock horloge) {
        this.horloge = horloge;
        this.service = service;
        this.export = export;
    }

    @PostMapping(produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('AGREMENT_CERTIFICAT_GENERER')")
    public ResponseEntity<byte[]> generer(@Valid @RequestBody SaisieGeneration s) {
        return pdf(service.generer(s.compagnieId()), HttpStatus.CREATED);
    }

    @PostMapping(value = "/{id}/reimpression", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('AGREMENT_CERTIFICAT_REIMPRIMER')")
    public ResponseEntity<byte[]> reimprimer(@PathVariable Long id, @Valid @RequestBody SaisieMotif s) {
        return pdf(service.reimprimer(id, s.motif()), HttpStatus.OK);
    }

    @PostMapping("/{id}/annulation")
    @PreAuthorize("hasAuthority('AGREMENT_CERTIFICAT_ANNULER')")
    public DetailVue annuler(@PathVariable Long id, @Valid @RequestBody SaisieMotif s) {
        return detail(service.annuler(id, s.motif(), s.version()));
    }

    /** Recherche dans le registre, page par page, du certificat le plus récent au plus ancien. */
    @GetMapping
    @PreAuthorize(LIRE)
    public PageVue<CertificatVue> rechercher(@RequestParam(required = false) String q,
                                             @RequestParam(required = false) Long compagnieId,
                                             @RequestParam(required = false) Long typeId,
                                             @RequestParam(required = false) StatutCertificat statut,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int taille) {
        return PageVue.de(service.rechercher(new CertificatService.Criteres(q, compagnieId, typeId, statut, du, au),
                PageVue.requete(page, taille, Sort.by(Sort.Order.desc("annee"), Sort.Order.desc("rang")))),
                CertificatVue::de);
    }

    /** Registre en CSV (« ; », UTF-8), pour Excel ; l'export est tracé. */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('AGREMENT_REGISTRE_EXPORTER')")
    public void exporter(@RequestParam(required = false) String q,
                         @RequestParam(required = false) Long compagnieId,
                         @RequestParam(required = false) Long typeId,
                         @RequestParam(required = false) StatutCertificat statut,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                         HttpServletResponse reponse) throws IOException {
        String csv = export.exporter(new CertificatService.Criteres(q, compagnieId, typeId, statut, du, au));
        reponse.setContentType("text/csv; charset=UTF-8");
        reponse.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"registre-certificats-" + LocalDate.now(horloge) + ".csv\"");
        try (Writer w = new OutputStreamWriter(reponse.getOutputStream(), StandardCharsets.UTF_8)) {
            w.write(csv);
        }
    }

    /** Détail d'un certificat ; chaque ouverture est tracée (D-16). */
    @GetMapping("/{id}")
    @PreAuthorize(LIRE)
    public DetailVue detail(@PathVariable Long id) {
        return detail(service.consulter(id));
    }

    /** Le certificat, ses impressions et les actions permises à l'agent connecté. */
    private DetailVue detail(Certificat c) {
        List<String> actions = new ArrayList<>();
        if (c.getStatut() == StatutCertificat.VALIDE
                && service.peut(PermissionsAgrement.CERTIFICAT_REIMPRIMER, c.getDirectionId())) {
            actions.add("REIMPRIMER");
        }
        if ((c.getStatut() == StatutCertificat.VALIDE || c.getStatut() == StatutCertificat.SUSPENDU)
                && service.peut(PermissionsAgrement.CERTIFICAT_ANNULER, c.getDirectionId())) {
            actions.add("ANNULER");
        }
        return new DetailVue(CertificatVue.de(c), c.getTitre(), c.getTexte(), c.getMentionBas(), c.getSignataireNom(),
                c.getSignataireFonction(), c.getMotifAnnulation(), c.getAnnuleLe(),
                service.impressions(c.getId()).stream().map(ImpressionVue::de).toList(), actions);
    }

    /** Envoie le PDF, à ouvrir dans le navigateur ; le numéro et l'identifiant passent dans les en-têtes. */
    private static ResponseEntity<byte[]> pdf(CertificatService.Imprime i, HttpStatus statut) {
        Certificat c = i.certificat();
        String fichier = "certificat-" + c.getNumero().replaceAll("[^A-Za-z0-9-]", "-")
                + (i.impression().getNature() == NatureImpression.DUPLICATA ? "-duplicata" : "") + ".pdf";
        return ResponseEntity.status(statut)
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fichier + "\"")
                .header("X-Certificat-Id", String.valueOf(c.getId()))
                .header("X-Certificat-Numero", c.getNumero())
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "X-Certificat-Id, X-Certificat-Numero")
                .body(i.pdf());
    }

    public record SaisieGeneration(@NotNull(message = "La compagnie est obligatoire.") Long compagnieId) {
    }

    public record SaisieMotif(@NotBlank(message = "Le motif est obligatoire.") @Size(max = 500, message = "500 caractères au plus.") String motif,
                              Integer version) {
    }

    public record CertificatVue(Long id, String numero, Long compagnieId, String raisonSociale, Long typeId,
                                String typeLibelle, LocalDate dateEmission, StatutCertificat statut, Long directionId,
                                int version) {
        static CertificatVue de(Certificat c) {
            return new CertificatVue(c.getId(), c.getNumero(), c.getCompagnie().getId(), c.getRaisonSociale(),
                    c.getType().getId(), c.getType().getLibelle(), c.getDateEmission(), c.getStatut(),
                    c.getDirectionId(), c.getVersion());
        }
    }

    public record ImpressionVue(Long id, NatureImpression nature, String motif, String empreinteSha256,
                                Instant imprimeLe, Long imprimePar) {
        static ImpressionVue de(Impression i) {
            return new ImpressionVue(i.getId(), i.getNature(), i.getMotif(), i.getEmpreinteSha256(), i.getImprimeLe(),
                    i.getImprimePar());
        }
    }

    public record DetailVue(CertificatVue certificat, String titre, String texte, String mentionBas,
                            String signataireNom, String signataireFonction, String motifAnnulation,
                            Instant annuleLe, List<ImpressionVue> impressions, List<String> actions) {
    }
}
