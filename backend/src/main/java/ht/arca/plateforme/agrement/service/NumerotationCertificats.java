package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Format du numéro de certificat (CER-04) : une série par année. Le format contient l'année
 * ({@code {AAAA}} ou {@code {AA}}) et le rang dans l'année ({@code {NNNN}}, autant de N que de
 * chiffres, complété par des zéros). Par défaut {@code {AAAA}-{NNNN}} donne 2027-0042.
 */
public final class NumerotationCertificats {

    private static final Pattern RANG = Pattern.compile("\\{(N+)}");
    private static final Pattern AUTORISE = Pattern.compile("([A-Za-z0-9/_.\\- ]|\\{AAAA}|\\{AA}|\\{N+})+");

    private NumerotationCertificats() {
    }

    /** Vérifie le format du numéro : l'année, et une seule fois le rang. */
    public static String verifierFormat(String format) {
        if (format == null || format.isBlank() || format.length() > 30 || !AUTORISE.matcher(format).matches()) {
            throw new ErreurMetier("FORMAT_INVALIDE",
                    "Le format du numéro s'écrit avec {AAAA} (ou {AA}), {NNNN} et des lettres, chiffres, -, / ou _.");
        }
        Matcher m = RANG.matcher(format);
        int rangs = 0;
        while (m.find()) {
            rangs++;
        }
        if (rangs != 1 || !(format.contains("{AAAA}") || format.contains("{AA}"))) {
            throw new ErreurMetier("FORMAT_INVALIDE",
                    "Le format du numéro doit contenir l'année ({AAAA} ou {AA}) et une seule fois le rang ({NNNN}).");
        }
        return format;
    }

    /** Compose un numéro à partir du format, de l'année et du rang. */
    public static String formater(String format, int annee, int rang) {
        Matcher m = RANG.matcher(format);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String chiffres = String.format("%0" + m.group(1).length() + "d", rang);
            m.appendReplacement(sb, Matcher.quoteReplacement(chiffres));
        }
        m.appendTail(sb);
        return sb.toString()
                .replace("{AAAA}", String.format("%04d", annee))
                .replace("{AA}", String.format("%02d", annee % 100));
    }
}
