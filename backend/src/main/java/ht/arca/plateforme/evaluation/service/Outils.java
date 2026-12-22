package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Petits outils du module. */
final class Outils {

    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String ALPHABET_CODE = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private Outils() {
    }

    static String dateFr(LocalDate d) {
        return d.format(DATE_FR);
    }

    static String nettoyer(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static void verifierVersion(Class<?> type, int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new ObjectOptimisticLockingFailureException(type, actuelle);
        }
    }

    static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Élément introuvable.");
    }

    /** Code de vérification d'une signature (XXXX-XXXX), même format que celui des feuilles de congé. */
    static String codeVerification(String contenu) {
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256").digest(contenu.getBytes(StandardCharsets.UTF_8));
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i == 4) {
                    code.append('-');
                }
                code.append(ALPHABET_CODE.charAt(empreinte[i] & 31));
            }
            return code.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
