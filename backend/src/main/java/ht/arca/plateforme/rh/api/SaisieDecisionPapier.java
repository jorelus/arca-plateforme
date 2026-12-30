package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.service.DecisionPapierService;
import java.io.IOException;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Formulaire commun à tous les modules pour enregistrer une décision signée sur papier par l'intérimaire extérieur du DG ou par
 * le ministre.
 *
 * @param motif commentaire d'un accord, ou motif d'un refus
 * @param signataire nom du ministre, pour un prêt du DG seulement
 * @param derogation dérogation au solde, pour un congé seulement
 */
public record SaisieDecisionPapier(boolean accorder, String motif, String signataire, String derogation,
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate signeeLe, Integer version,
                                   MultipartFile fichier) {

    /** Le document envoyé ; vide si aucun fichier n'est joint, ce que le service refuse. */
    public DecisionPapierService.Document document() throws IOException {
        return fichier == null || fichier.isEmpty() ? null : new DecisionPapierService.Document(signataire, signeeLe,
                fichier.getOriginalFilename(), fichier.getContentType(), fichier.getInputStream());
    }

    /** Affiche le document signé dans le navigateur. */
    public static ResponseEntity<Resource> afficher(DecisionPapierService.Fichier f) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.decision().getTypeMime()))
                .contentLength(f.decision().getTaille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(f.decision().getNomFichier(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(f.contenu());
    }
}
