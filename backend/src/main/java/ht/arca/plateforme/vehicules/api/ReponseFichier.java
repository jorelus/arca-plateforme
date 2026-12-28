package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Fichier affiché dans la page : seuls JPEG, PNG et PDF sont acceptés, et le type n'est pas deviné. */
final class ReponseFichier {

    private ReponseFichier() {
    }

    static ResponseEntity<Resource> de(FichierJoint f, Resource contenu) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.getTypeMime())).contentLength(f.getTaille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(f.getNom(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(contenu);
    }

    /** Ce que la liste montre d'un fichier joint. {@code retirable} : faux pour une facture, dès le lendemain. */
    record FichierVue(Long id, String nom, String typeMime, long taille, boolean retirable) {

        static FichierVue de(FichierJoint f) {
            return de(f, true);
        }

        static FichierVue de(FichierJoint f, boolean retirable) {
            return new FichierVue(f.getId(), f.getNom(), f.getTypeMime(), f.getTaille(), retirable);
        }
    }
}
