package ht.arca.plateforme.rh.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Petits outils de saisie. */
final class Textes {

    private Textes() {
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
