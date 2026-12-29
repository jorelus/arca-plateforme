package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.ConsultationJournal;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Journal d'audit : recherche et export (SOC-10). */
@RestController
@RequestMapping("/api/journal")
public class JournalControleur {

    private final ConsultationJournal consultation;
    private final Clock horloge;

    public JournalControleur(ConsultationJournal consultation, Clock horloge) {
        this.horloge = horloge;
        this.consultation = consultation;
    }

    /** Une page du journal d'audit, selon les filtres fournis (tous facultatifs). */
    @GetMapping
    @PreAuthorize("hasAuthority('SOCLE_AUDIT_LIRE')")
    public ConsultationJournal.Page rechercher(
            @RequestParam(required = false) String identifiant,
            @RequestParam(required = false) Module module,
            @RequestParam(required = false) ActionAudit action,
            @RequestParam(required = false) String entiteType,
            @RequestParam(required = false) String entiteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) Boolean echecs,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille) {
        return consultation.rechercher(
                new ConsultationJournal.Criteres(identifiant, module, action, entiteType, entiteId, du, au, echecs),
                Math.max(page, 0), Math.min(Math.max(taille, 1), 200));
    }

    /** Exporte le journal filtré dans un fichier. */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('SOCLE_AUDIT_EXPORTER')")
    public void exporter(
            @RequestParam(required = false) String identifiant,
            @RequestParam(required = false) Module module,
            @RequestParam(required = false) ActionAudit action,
            @RequestParam(required = false) String entiteType,
            @RequestParam(required = false) String entiteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) Boolean echecs,
            HttpServletResponse reponse) throws IOException {
        // Écrit d'abord en mémoire : en cas d'erreur, la réponse reste une erreur propre.
        java.io.StringWriter tampon = new java.io.StringWriter();
        consultation.exporter(
                new ConsultationJournal.Criteres(identifiant, module, action, entiteType, entiteId, du, au, echecs), tampon);
        reponse.setContentType("text/csv; charset=UTF-8");
        reponse.setHeader("Content-Disposition",
                "attachment; filename=\"journal-audit-" + LocalDate.now(horloge) + ".csv\"");
        try (Writer w = new OutputStreamWriter(reponse.getOutputStream(), StandardCharsets.UTF_8)) {
            w.write(tampon.toString());
        }
    }
}
