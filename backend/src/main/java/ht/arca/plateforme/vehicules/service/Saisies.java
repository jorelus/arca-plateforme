package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Petits contrôles communs aux saisies du module. */
final class Saisies {

    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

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

    static String obligatoire(String s, int max, String champ) {
        return present(texte(s, max, champ), champ);
    }

    /** Champ obligatoire. */
    static <T> T present(T valeur, String champ) {
        if (valeur == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", champ + " : à remplir.");
        }
        return valeur;
    }

    /** Nombre entre deux bornes ; un champ vide est accepté. */
    static Integer entre(Integer n, int min, int max, String champ) {
        if (n != null && (n < min || n > max)) {
            throw new ErreurMetier("NOMBRE_INVALIDE", champ + " : entre " + min + " et " + max + ".");
        }
        return n;
    }

    /** Montant ou quantité à deux décimales au plus, positif ou nul. */
    static BigDecimal montant(BigDecimal m, String champ) {
        if (m == null) {
            return null;
        }
        if (m.signum() < 0 || m.stripTrailingZeros().scale() > 2 || m.compareTo(new BigDecimal("999999999999")) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", champ + " : un nombre positif, avec deux décimales au plus.");
        }
        return m;
    }

    /** Date qui ne peut pas être dans le futur ; un champ vide est accepté. */
    static LocalDate pasFuture(LocalDate d, LocalDate aujourdhui, String champ) {
        if (d != null && d.isAfter(aujourdhui)) {
            throw new ErreurMetier("DATE_FUTURE", champ + " : pas après aujourd'hui.");
        }
        return d;
    }

    /** 05/03/2026. */
    static String dateFr(LocalDate d) {
        return d == null ? "" : d.format(DATE_FR);
    }
}
