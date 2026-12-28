package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lecture des fichiers CSV (export de pointeuse) : UTF-8, séparateur « ; » (celui d'Excel en français),
 * une ligne d'en-tête facultative. Les valeurs entre guillemets sont acceptées.
 */
final class LecteurCsv {

    static final int LIGNES_MAX = 5000;

    record Ligne(int numero, List<String> valeurs) {
        String valeur(int i) {
            return i < valeurs.size() ? valeurs.get(i) : "";
        }
    }

    private LecteurCsv() {
    }

    /** @param premiereColonne nom de la première colonne de l'en-tête, pour la reconnaître et l'ignorer */
    static List<Ligne> lire(byte[] contenu, String premiereColonne) {
        if (contenu == null || contenu.length == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        String texte = new String(contenu, StandardCharsets.UTF_8);
        if (texte.startsWith("﻿")) {
            texte = texte.substring(1);
        }
        String[] brutes = texte.split("\\r?\\n");
        List<Ligne> lignes = new ArrayList<>();
        for (int i = 0; i < brutes.length; i++) {
            String brute = brutes[i];
            if (brute.isBlank()) {
                continue;
            }
            List<String> valeurs = decouper(brute);
            if (lignes.isEmpty() && i == 0 && valeurs.get(0).toLowerCase(Locale.ROOT).startsWith(premiereColonne)) {
                continue;
            }
            lignes.add(new Ligne(i + 1, valeurs));
            if (lignes.size() > LIGNES_MAX) {
                throw new ErreurMetier("FICHIER_TROP_GRAND", "Le fichier dépasse " + LIGNES_MAX + " lignes.");
            }
        }
        if (lignes.isEmpty()) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier ne contient aucune ligne de données.");
        }
        return lignes;
    }

    /** Découpe une ligne aux points-virgules, sauf entre guillemets ; deux guillemets de suite en valent un. */
    private static List<String> decouper(String ligne) {
        List<String> valeurs = new ArrayList<>();
        StringBuilder courant = new StringBuilder();
        boolean entreGuillemets = false;
        for (int i = 0; i < ligne.length(); i++) {
            char c = ligne.charAt(i);
            if (c == '"') {
                if (entreGuillemets && i + 1 < ligne.length() && ligne.charAt(i + 1) == '"') {
                    courant.append('"');
                    i++;
                } else {
                    entreGuillemets = !entreGuillemets;
                }
            } else if (c == ';' && !entreGuillemets) {
                valeurs.add(courant.toString().trim());
                courant.setLength(0);
            } else {
                courant.append(c);
            }
        }
        valeurs.add(courant.toString().trim());
        return valeurs;
    }

    /** Erreurs de plusieurs lignes, rendues en une fois : rien n'est enregistré tant qu'il en reste. */
    static ErreurMetier erreurs(List<String> erreurs) {
        int max = Math.min(erreurs.size(), 20);
        String detail = String.join(" ", erreurs.subList(0, max))
                + (erreurs.size() > max ? " … et " + (erreurs.size() - max) + " autre(s) erreur(s)." : "");
        return new ErreurMetier("FICHIER_INVALIDE", "Rien n'a été enregistré. " + detail);
    }
}
