package ht.arca.plateforme.commun.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;

/** Écriture de texte dans un PDF, avec les polices standard, et logo de l'ARCA. */
public final class TextePdf {

    private TextePdf() {
    }

    /** Logo de l'ARCA, {@code null} s'il manque. */
    public static byte[] logo() {
        try (InputStream in = TextePdf.class.getResourceAsStream("/commun/logo-arca.png")) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Écrit un texte à une position donnée. */
    public static void ecrire(PDPageContentStream cs, PDFont police, float taille, String texte, float x, float y)
            throws IOException {
        cs.beginText();
        cs.setFont(police, taille);
        cs.newLineAtOffset(x, y);
        cs.showText(propre(texte, police));
        cs.endText();
    }

    public static float largeurTexte(PDFont police, float taille, String texte) throws IOException {
        return police.getStringWidth(propre(texte, police)) / 1000 * taille;
    }

    /** Coupe un texte en lignes qui tiennent dans la largeur ; un mot trop long reste seul sur sa ligne. */
    public static List<String> couper(String texte, PDFont police, float taille, float largeurMax) throws IOException {
        List<String> lignes = new ArrayList<>();
        StringBuilder ligne = new StringBuilder();
        for (String mot : texte.trim().split("\\s+")) {
            String essai = ligne.isEmpty() ? mot : ligne + " " + mot;
            if (largeurTexte(police, taille, essai) <= largeurMax || ligne.isEmpty()) {
                ligne.setLength(0);
                ligne.append(essai);
            } else {
                lignes.add(ligne.toString());
                ligne.setLength(0);
                ligne.append(mot);
            }
        }
        if (!ligne.isEmpty()) {
            lignes.add(ligne.toString());
        }
        return lignes;
    }

    /** Remplace les caractères que la police standard ne sait pas écrire (hors Latin-1 étendu). */
    public static String propre(String texte, PDFont police) {
        if (texte == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(texte.length());
        texte.codePoints().forEach(cp -> {
            String c = new String(Character.toChars(cp));
            try {
                police.encode(c);
                sb.append(c);
            } catch (IOException | IllegalArgumentException e) {
                sb.append(Character.isWhitespace(cp) || Character.isSpaceChar(cp) ? " " : "?");
            }
        });
        return sb.toString();
    }
}
