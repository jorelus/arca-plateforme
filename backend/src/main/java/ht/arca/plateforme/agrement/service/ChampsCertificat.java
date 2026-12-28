package ht.arca.plateforme.agrement.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Champs utilisables dans le texte d'un modèle de certificat, entre accolades. Un passage entre
 * crochets, par exemple « [, représentée par {representant}] », n'est imprimé que si tous les
 * champs qu'il contient ont une valeur.
 */
public final class ChampsCertificat {

    public static final Map<String, String> CHAMPS;

    static {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("raison_sociale", "Raison sociale de la compagnie");
        c.put("sigle", "Sigle de la compagnie");
        c.put("type", "Type de compagnie (assureur, courtier…)");
        c.put("identifiant_legal", "Identifiant légal (NIF ou numéro d'immatriculation)");
        c.put("adresse", "Adresse du siège");
        c.put("representant", "Représentant légal");
        c.put("numero", "Numéro du certificat (AAAA-NNNN)");
        c.put("reference_decision", "Référence de la décision d'approbation");
        c.put("date_decision", "Date de la décision d'approbation, en toutes lettres");
        c.put("date_emission", "Date d'émission du certificat, en toutes lettres");
        CHAMPS = java.util.Collections.unmodifiableMap(c);
    }

    private static final Pattern CHAMP = Pattern.compile("\\{([a-z_]+)}");
    private static final Pattern FACULTATIF = Pattern.compile("\\[([^\\[\\]]*)]");

    private ChampsCertificat() {
    }

    /** Champs inconnus utilisés dans un texte (fautes de frappe), dans l'ordre alphabétique. */
    public static Set<String> inconnus(String texte) {
        Set<String> inconnus = new TreeSet<>();
        Matcher m = CHAMP.matcher(texte == null ? "" : texte);
        while (m.find()) {
            if (!CHAMPS.containsKey(m.group(1))) {
                inconnus.add(m.group(1));
            }
        }
        return inconnus;
    }

    /**
     * Remplace les champs par leurs valeurs ; un champ sans valeur devient vide, et un passage
     * entre crochets disparaît si l'un de ses champs est sans valeur.
     */
    public static String remplir(String texte, Map<String, String> valeurs) {
        if (texte == null) {
            return null;
        }
        Matcher f = FACULTATIF.matcher(texte);
        StringBuilder sansVides = new StringBuilder();
        while (f.find()) {
            String passage = f.group(1);
            Matcher c = CHAMP.matcher(passage);
            boolean complet = true;
            while (c.find()) {
                String v = valeurs.get(c.group(1));
                complet &= v != null && !v.isBlank();
            }
            f.appendReplacement(sansVides, Matcher.quoteReplacement(complet ? passage : ""));
        }
        f.appendTail(sansVides);
        return remplacer(sansVides.toString(), valeurs);
    }

    /** Remplace chaque champ du texte par sa valeur ; un champ sans valeur devient vide. */
    private static String remplacer(String texte, Map<String, String> valeurs) {
        Matcher m = CHAMP.matcher(texte);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = valeurs.getOrDefault(m.group(1), "");
            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? "" : v));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
