package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.service.PhotoService;
import java.io.IOException;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Photos des agents (D-56). Lecture : tout agent connecté. Pose et retrait : l'agent pour lui-même
 * (Mon profil), ou un administrateur qui gère le compte.
 */
@RestController
public class PhotoControleur {

    private final PhotoService photos;

    public PhotoControleur(PhotoService photos) {
        this.photos = photos;
    }

    /** La photo d'un agent, à garder en cache par le navigateur seulement (cache privé). */
    @GetMapping("/api/utilisateurs/{id}/photo")
    public ResponseEntity<byte[]> lire(@PathVariable Long id) {
        PhotoService.Photo p = photos.lire(id).orElseThrow(() -> ErreurMetier.introuvable("Pas de photo."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(p.typeMime()))
                // L'adresse change avec la photo (?v=…) : le navigateur peut la garder une journée.
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(p.contenu());
    }

    @PostMapping("/api/profil/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void poserLaMienne(@RequestParam("fichier") MultipartFile fichier) throws IOException {
        photos.poserLaMienne(fichier.getBytes());
    }

    @DeleteMapping("/api/profil/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerLaMienne() {
        photos.retirerLaMienne();
    }

    @PostMapping("/api/utilisateurs/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public void poser(@PathVariable Long id, @RequestParam("fichier") MultipartFile fichier) throws IOException {
        photos.poser(id, fichier.getBytes());
    }

    @DeleteMapping("/api/utilisateurs/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public void retirer(@PathVariable Long id) {
        photos.retirer(id);
    }
}
