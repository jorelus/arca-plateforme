package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Fichiers du module RH, hors base, sur un volume dédié (section 8.2) : en base le chemin relatif,
 * la taille et l'empreinte SHA-256. Le nom sur disque est tiré au hasard ; le nom d'origine reste en
 * base. Répertoire : {@code ARCA_FICHIERS_REPERTOIRE}.
 */
@Component
public class StockageFichiers {

    /** Fichier écrit : chemin relatif au répertoire, taille, empreinte. */
    public record Ecrit(String chemin, long taille, String empreinte) {
    }

    private final Path racine;

    public StockageFichiers(@Value("${arca.fichiers.repertoire}") String repertoire) {
        this.racine = Path.of(repertoire).toAbsolutePath().normalize();
    }

    /** Écrit un fichier sous un nom tiré au hasard et calcule son empreinte SHA-256 pendant la copie. */
    public Ecrit ecrire(String sousDossier, InputStream contenu) {
        String relatif = sousDossier + "/" + LocalDate.now().getYear() + "/" + UUID.randomUUID();
        Path cible = resoudre(relatif);
        try {
            Files.createDirectories(cible.getParent());
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long taille;
            try (DigestInputStream in = new DigestInputStream(contenu, sha)) {
                taille = Files.copy(in, cible, StandardCopyOption.REPLACE_EXISTING);
            }
            return new Ecrit(relatif, taille, HexFormat.of().formatHex(sha.digest()));
        } catch (IOException e) {
            throw new UncheckedIOException("Écriture du fichier impossible", e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ouvre un fichier enregistré. */
    public Resource lire(String relatif) {
        Path p = resoudre(relatif);
        if (!Files.isRegularFile(p)) {
            throw ErreurMetier.introuvable("Fichier introuvable sur le volume des pièces.");
        }
        return new FileSystemResource(p);
    }

    /** Efface un fichier ; sans effet s'il n'existe plus. */
    public void supprimer(String relatif) {
        try {
            Files.deleteIfExists(resoudre(relatif));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Chemin complet d'un fichier ; refuse un chemin qui sortirait du répertoire de stockage. */
    private Path resoudre(String relatif) {
        Path p = racine.resolve(relatif).normalize();
        if (!p.startsWith(racine)) {
            throw new IllegalArgumentException("Chemin hors du répertoire des fichiers");
        }
        return p;
    }
}
