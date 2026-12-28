package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.domaine.FichierFacture;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Facture affichée dans la page : seuls JPEG, PNG et PDF sont acceptés, et le type n'est pas deviné. */
public final class ReponseFacture {

    private ReponseFacture() {
    }

    public static ResponseEntity<Resource> de(FichierFacture f, Resource contenu) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.getTypeMime())).contentLength(f.getTaille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(f.getNom(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(contenu);
    }

    /** Ce que la liste montre d'une facture ; {@code retirable} : ajoutée aujourd'hui, elle peut encore être retirée. */
    public record FactureVue(Long id, String nom, String typeMime, long taille, boolean retirable) {

        public static FactureVue de(FichierFacture f, boolean retirable) {
            return new FactureVue(f.getId(), f.getNom(), f.getTypeMime(), f.getTaille(), retirable);
        }
    }
}
