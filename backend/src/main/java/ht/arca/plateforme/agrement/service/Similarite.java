package ht.arca.plateforme.agrement.service;

import java.util.HashSet;
import java.util.Set;

/**
 * Ressemblance de deux noms normalisés, par trigrammes (même définition que l'extension
 * PostgreSQL pg_trgm) : nombre de trigrammes communs divisé par le nombre de trigrammes
 * distincts des deux noms, entre 0 (rien de commun) et 1 (identiques).
 *
 * <p>Calculée en Java : le registre compte quelques centaines de noms, et la base n'a ainsi
 * besoin d'aucune extension.
 */
public final class Similarite {

    private Similarite() {
    }

    /** Ressemblance de deux noms, de 0 à 1 : part des trigrammes communs (même principe que pg_trgm). */
    public static double entre(String a, String b) {
        Set<String> ta = trigrammes(a);
        Set<String> tb = trigrammes(b);
        if (ta.isEmpty() || tb.isEmpty()) {
            return 0;
        }
        Set<String> communs = new HashSet<>(ta);
        communs.retainAll(tb);
        int union = ta.size() + tb.size() - communs.size();
        return (double) communs.size() / union;
    }

    /** Groupes de trois lettres de chaque mot, complété d'espaces au début et à la fin. */
    static Set<String> trigrammes(String s) {
        Set<String> t = new HashSet<>();
        if (s == null) {
            return t;
        }
        for (String mot : s.trim().split("\\s+")) {
            if (mot.isEmpty()) {
                continue;
            }
            String m = "  " + mot + " ";
            for (int i = 0; i + 3 <= m.length(); i++) {
                t.add(m.substring(i, i + 3));
            }
        }
        return t;
    }
}
