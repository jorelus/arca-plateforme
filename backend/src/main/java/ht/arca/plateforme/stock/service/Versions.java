package ht.arca.plateforme.stock.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Contrôle de la version envoyée par l'interface (verrouillage optimiste, section 8.2). */
final class Versions {

    private Versions() {
    }

    static void verifier(Class<?> type, int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new ObjectOptimisticLockingFailureException(type, actuelle);
        }
    }

    static String nettoyer(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
