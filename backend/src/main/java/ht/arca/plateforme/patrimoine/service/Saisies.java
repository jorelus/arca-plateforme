package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Petits contrôles communs aux saisies du module. */
final class Saisies {

    private Saisies() {
    }

    static void verifierVersion(Class<?> type, int actuelle, Integer attendue) {
        if (attendue != null && attendue != actuelle) {
            throw new ObjectOptimisticLockingFailureException(type, actuelle);
        }
    }

    /** Texte nettoyé, {@code null} s'il est vide ; refusé s'il dépasse la longueur permise. */
    static String texte(String s, int max, String champ) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        if (t.length() > max) {
            throw new ErreurMetier("TEXTE_TROP_LONG", champ + " : " + max + " caractères au plus.");
        }
        return t;
    }

    /** Texte nettoyé d'un champ obligatoire, ou une erreur qui nomme le champ. */
    static String obligatoire(String s, int max, String champ) {
        String t = texte(s, max, champ);
        if (t == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", champ + " : à remplir.");
        }
        return t;
    }
}
