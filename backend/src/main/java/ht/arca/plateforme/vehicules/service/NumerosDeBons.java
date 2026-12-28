package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Numéros de série saisis à la main : « A00120 à A00169, A00180 ». */
final class NumerosDeBons {

    private static final int MAX = 5000;
    private static final Pattern NUMERO = Pattern.compile("([\\p{L}\\d/._ -]*?)(\\d{1,12})");
    private static final Pattern SUITE = Pattern.compile("(.+?)\\s+(?:à|a|au|-|–)\\s+(.+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUITE_DE_CHIFFRES = Pattern.compile("(\\d+)[-–](\\d+)");

    private NumerosDeBons() {
    }

    /** Tous les numéros d'une saisie, sans doublon. */
    static List<String> lire(String saisie) {
        LinkedHashSet<String> tous = new LinkedHashSet<>();
        for (String partie : saisie.split("[,;\\n]")) {
            String p = partie.trim();
            if (p.isEmpty()) {
                continue;
            }
            Matcher m = SUITE_DE_CHIFFRES.matcher(p);
            if (!m.matches()) {
                m = SUITE.matcher(p);
            }
            for (String n : m.matches() ? suite(m.group(1), m.group(2)) : suite(p, p)) {
                if (!tous.add(n)) {
                    throw new ErreurMetier("NUMERO_EN_DOUBLE", "Le numéro " + n + " est écrit deux fois.");
                }
            }
            if (tous.size() > MAX) {
                throw tropLong();
            }
        }
        return List.copyOf(tous);
    }

    /** Du premier au dernier numéro ; les zéros du début sont gardés. */
    static List<String> suite(String premier, String dernier) {
        Matcher a = decouper(premier);
        Matcher z = decouper(dernier);
        long du = Long.parseLong(a.group(2));
        long au = Long.parseLong(z.group(2));
        boolean memeForme = a.group(2).length() == z.group(2).length() || (!a.group(2).startsWith("0") && !z.group(2).startsWith("0"));
        if (!a.group(1).equals(z.group(1)) || !memeForme || au < du) {
            throw new ErreurMetier("NUMEROS_INVALIDES", "Les numéros " + premier.trim() + " et " + dernier.trim() + " ne se suivent pas.");
        }
        if (au - du >= MAX) {
            throw tropLong();
        }
        List<String> numeros = new ArrayList<>();
        for (long n = du; n <= au; n++) {
            numeros.add(a.group(1) + ("%0" + a.group(2).length() + "d").formatted(n));
        }
        return numeros;
    }

    /** Sépare le début du numéro et ses derniers chiffres, qui seuls augmentent d'un bon à l'autre. */
    private static Matcher decouper(String numero) {
        String n = numero == null ? "" : numero.trim().toUpperCase();
        Matcher m = NUMERO.matcher(n);
        if (n.length() > 30 || !m.matches()) {
            throw new ErreurMetier("NUMEROS_INVALIDES", "Numéro de bon invalide" + (n.isEmpty() ? "." : " : " + n + ".") + " Il se termine par des chiffres.");
        }
        return m;
    }

    private static ErreurMetier tropLong() {
        return new ErreurMetier("NUMEROS_INVALIDES", MAX + " bons au plus à la fois.");
    }
}
