package ht.arca.plateforme.rh.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Petits outils de saisie. */
final class Textes {

    private Textes() {
    }

    private static final java.time.format.DateTimeFormatter DATE_FR =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** 05/03/2026. */
    static String dateFr(java.time.LocalDate d) {
        return d == null ? "" : d.format(DATE_FR);
    }

    static String nettoyer(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static void verifierVersion(Class<?> type, int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new ObjectOptimisticLockingFailureException(type, actuelle);
        }
    }
}
