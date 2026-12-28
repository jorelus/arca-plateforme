package ht.arca.plateforme.agrement.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Normalisation des noms de compagnie (D-27, section 4.4) : majuscules, sans accents, sans
 * ponctuation et sans forme juridique. Deux noms dont la forme normalisée est identique sont
 * considérés comme le même nom.
 *
 * <p>La même règle doit servir au site web pour la recherche publique (D-28) : elle est décrite
 * dans {@code docs/site-web-noms.md}.
 */
public final class NormalisationNom {

    /** Formes juridiques retirées, écrites après normalisation (sans points ni accents). */
    static final List<String> FORMES_JURIDIQUES = List.of(
            "SOCIETE ANONYME D ASSURANCES", "SOCIETE ANONYME", "SOCIETE A RESPONSABILITE LIMITEE",
            "SOCIETE EN NOM COLLECTIF", "SOCIETE PAR ACTIONS SIMPLIFIEE", "SOCIETE ANONYME MIXTE",
            "SOCIETE D ECONOMIE MIXTE", "ET CIE", "ET COMPAGNIE",
            "SA", "SAM", "SAS", "SARL", "SEM", "SNC", "SCS", "INC", "LTD", "LTEE", "LLC", "CORP", "CIE");

    private static final Set<String> FORMES_UN_MOT = Set.copyOf(FORMES_JURIDIQUES.stream()
            .filter(f -> !f.contains(" ")).toList());
    private static final List<List<String>> FORMES_PLUSIEURS_MOTS = FORMES_JURIDIQUES.stream()
            .filter(f -> f.contains(" ")).map(f -> List.of(f.split(" "))).toList();

    private NormalisationNom() {
    }

    /** Met un nom sous une forme comparable : majuscules, sans accents, ponctuation ni forme juridique. */
    public static String normaliser(String nom) {
        if (nom == null) {
            return "";
        }
        String s = Normalizer.normalize(nom, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.toUpperCase(Locale.ROOT)
                .replace("&", " ET ")
                .replace(".", "")                     // S.A. → SA, Cie. → CIE
                .replaceAll("[^A-Z0-9]+", " ")        // apostrophes, tirets, virgules… → espace
                .trim();
        if (s.isEmpty()) {
            return s;
        }
        List<String> mots = new ArrayList<>(Arrays.asList(s.split(" ")));
        List<String> sansFormes = retirerFormes(mots);
        // Un nom fait seulement d'une forme juridique garde ses mots.
        return String.join(" ", sansFormes.isEmpty() ? mots : sansFormes);
    }

    /** Retire les formes juridiques (S.A., société anonyme…), y compris celles de plusieurs mots. */
    private static List<String> retirerFormes(List<String> mots) {
        List<String> resultat = new ArrayList<>();
        int i = 0;
        suivant:
        while (i < mots.size()) {
            for (List<String> forme : FORMES_PLUSIEURS_MOTS) {
                if (i + forme.size() <= mots.size() && mots.subList(i, i + forme.size()).equals(forme)) {
                    i += forme.size();
                    continue suivant;
                }
            }
            String mot = mots.get(i++);
            if (!FORMES_UN_MOT.contains(mot)) {
                resultat.add(mot);
            }
        }
        return resultat;
    }
}
