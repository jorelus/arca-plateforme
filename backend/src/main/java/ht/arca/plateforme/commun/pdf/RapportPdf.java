package ht.arca.plateforme.commun.pdf;

import static ht.arca.plateforme.commun.pdf.TextePdf.couper;
import static ht.arca.plateforme.commun.pdf.TextePdf.ecrire;
import static ht.arca.plateforme.commun.pdf.TextePdf.largeurTexte;
import static ht.arca.plateforme.commun.pdf.TextePdf.propre;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Rapport à imprimer, en A4 couché : en-tête de l'ARCA, chiffres clés et tableaux. Un tableau continue sur la page
 * suivante avec ses titres de colonnes, et chaque page porte son numéro.
 */
public final class RapportPdf implements AutoCloseable {

    private static final float MARGE = 36;
    private static final float BAS = 44;
    private static final float TEXTE = 8.5f;
    private static final float INTERLIGNE = 10.5f;
    private static final float RETRAIT = 4;
    private static final int LIGNES_MAX = 30;
    private static final Color ENCRE = new Color(0x1f, 0x29, 0x33);
    private static final Color GRIS = new Color(0x5b, 0x66, 0x70);
    private static final Color TRAIT = new Color(0xc9, 0xd0, 0xd6);
    private static final Color FOND = new Color(0xee, 0xf1, 0xf4);
    private static final Color ALERTE = new Color(0xa9, 0x3a, 0x24);

    private final PDDocument doc = new PDDocument();
    private final PDFont normale = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont grasse = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final String titre;
    private final float largeur = PDRectangle.A4.getHeight();
    private final float hauteur = PDRectangle.A4.getWidth();
    private PDPageContentStream cs;
    private float y;

    /** Chiffre clé, en grand, avec ce qu'il compte. */
    public record Chiffre(String valeur, String libelle) {
    }

    /** {@code poids} : part de la largeur du tableau. {@code nombre} : aligné à droite. */
    public record Colonne(String titre, float poids, boolean nombre) {

        public static Colonne texte(String titre, float poids) {
            return new Colonne(titre, poids, false);
        }

        public static Colonne nombre(String titre, float poids) {
            return new Colonne(titre, poids, true);
        }
    }

    /** Ouvre le rapport ; {@code precisions} : période, filtres et date, une par ligne sous le titre. */
    public RapportPdf(String titre, List<String> precisions) {
        this.titre = titre;
        try {
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle(titre);
            info.setAuthor("Autorité de Régulation et de Contrôle des Assurances");
            info.setCreator("SIGA");
            nouvellePage();
            enTete(precisions);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Ajoute une rangée de chiffres clés. */
    public RapportPdf chiffres(List<Chiffre> chiffres) {
        try {
            float pas = utile() / chiffres.size();
            placer(48);
            for (int i = 0; i < chiffres.size(); i++) {
                Chiffre c = chiffres.get(i);
                float x = MARGE + i * pas;
                cs.setNonStrokingColor(FOND);
                cs.addRect(x, y - 40, pas - (i == chiffres.size() - 1 ? 0 : 8), 40);
                cs.fill();
                cs.setNonStrokingColor(ENCRE);
                ecrire(cs, grasse, 13, c.valeur(), x + 8, y - 17);
                cs.setNonStrokingColor(GRIS);
                ecrire(cs, normale, 8, c.libelle(), x + 8, y - 31);
            }
            y -= 48;
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Ajoute une note ; {@code alerte} : écrite en rouge. */
    public RapportPdf note(String texte, boolean alerte) {
        try {
            for (String ligne : couper(texte, normale, TEXTE, utile())) {
                placer(INTERLIGNE);
                cs.setNonStrokingColor(alerte ? ALERTE : GRIS);
                ecrire(cs, normale, TEXTE, ligne, MARGE, y - TEXTE);
                y -= INTERLIGNE;
            }
            y -= 4;
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Ajoute un tableau. Dans une cellule, un retour à la ligne est gardé. {@code total} : dernière ligne en gras, ou
     * {@code null}. {@code vide} : phrase écrite à la place d'un tableau sans ligne.
     */
    public RapportPdf tableau(String nom, List<Colonne> colonnes, List<List<String>> lignes, List<String> total, String vide) {
        try {
            float[] largeurs = new float[colonnes.size()];
            float somme = (float) colonnes.stream().mapToDouble(Colonne::poids).sum();
            for (int i = 0; i < largeurs.length; i++) {
                largeurs[i] = utile() * colonnes.get(i).poids() / somme;
            }
            List<List<String>> titres = decouper(colonnes.stream().map(Colonne::titre).toList(), largeurs, grasse);
            List<List<String>> premiere = lignes.isEmpty() ? List.of() : decouper(lignes.getFirst(), largeurs, normale);
            // Le nom ne reste pas seul en bas de page : il lui faut les titres et une ligne.
            placer(26 + hauteurDe(titres) + hauteurDe(premiere));
            y -= 10;
            cs.setNonStrokingColor(ENCRE);
            ecrire(cs, grasse, 11, nom, MARGE, y - 10);
            y -= 16;
            if (lignes.isEmpty()) {
                return note(vide, false);
            }
            ligneDeTitres(colonnes, titres, largeurs);
            for (List<String> ligne : lignes) {
                ligne(colonnes, titres, largeurs, decouper(ligne, largeurs, normale), normale);
            }
            if (total != null) {
                ligne(colonnes, titres, largeurs, decouper(total, largeurs, grasse), grasse);
            }
            y -= 4;
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Numérote les pages et rend le fichier. */
    public byte[] terminer() {
        try (ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            cs.close();
            int pages = doc.getNumberOfPages();
            for (int i = 0; i < pages; i++) {
                try (PDPageContentStream pied = new PDPageContentStream(doc, doc.getPage(i), AppendMode.APPEND, true, true)) {
                    pied.setNonStrokingColor(GRIS);
                    ecrire(pied, normale, 8, "SIGA · " + titre, MARGE, 24);
                    String numero = "Page " + (i + 1) + " sur " + pages;
                    ecrire(pied, normale, 8, numero, largeur - MARGE - largeurTexte(normale, 8, numero), 24);
                }
            }
            doc.save(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Production du rapport en PDF impossible", e);
        }
    }

    @Override
    public void close() {
        try {
            doc.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private float utile() {
        return largeur - 2 * MARGE;
    }

    /** Logo, nom de l'ARCA, titre et précisions. */
    private void enTete(List<String> precisions) throws IOException {
        float x = MARGE;
        byte[] logo = TextePdf.logo();
        if (logo != null) {
            cs.drawImage(PDImageXObject.createFromByteArray(doc, logo, "logo"), MARGE, y - 52, 52, 52);
            x += 64;
        }
        cs.setNonStrokingColor(GRIS);
        ecrire(cs, normale, 9, "Autorité de Régulation et de Contrôle des Assurances (ARCA)", x, y - 10);
        cs.setNonStrokingColor(ENCRE);
        ecrire(cs, grasse, 17, titre, x, y - 30);
        float ligne = y - 45;
        for (String p : precisions) {
            for (String morceau : couper(p, normale, 9, largeur - MARGE - x)) {
                ecrire(cs, normale, 9, morceau, x, ligne);
                ligne -= 12;
            }
        }
        y = Math.min(y - 60, ligne) - 4;
    }

    private void nouvellePage() throws IOException {
        if (cs != null) {
            cs.close();
        }
        PDPage page = new PDPage(new PDRectangle(largeur, hauteur));
        doc.addPage(page);
        cs = new PDPageContentStream(doc, page);
        y = hauteur - MARGE;
    }

    /** Passe à la page suivante s'il ne reste pas cette hauteur ; vrai si la page a changé. */
    private boolean placer(float besoin) throws IOException {
        if (y - besoin >= BAS || y == hauteur - MARGE) {
            return false;
        }
        nouvellePage();
        return true;
    }

    /** Écrit une ligne ; en haut d'une nouvelle page, les titres de colonnes se répètent. */
    private void ligne(List<Colonne> colonnes, List<List<String>> titres, float[] largeurs, List<List<String>> cellules, PDFont police)
            throws IOException {
        if (placer(hauteurDe(cellules))) {
            ligneDeTitres(colonnes, titres, largeurs);
        }
        cs.setNonStrokingColor(ENCRE);
        cellules(colonnes, largeurs, cellules, police);
    }

    private void ligneDeTitres(List<Colonne> colonnes, List<List<String>> titres, float[] largeurs) throws IOException {
        float h = hauteurDe(titres);
        cs.setNonStrokingColor(FOND);
        cs.addRect(MARGE, y - h, utile(), h);
        cs.fill();
        cs.setNonStrokingColor(ENCRE);
        cellules(colonnes, largeurs, titres, grasse);
    }

    /** Écrit les cellules d'une ligne et le trait qui la ferme. */
    private void cellules(List<Colonne> colonnes, float[] largeurs, List<List<String>> cellules, PDFont police) throws IOException {
        float x = MARGE;
        for (int i = 0; i < cellules.size(); i++) {
            float ligne = y - RETRAIT - TEXTE + 1;
            for (String t : cellules.get(i)) {
                float debut = colonnes.get(i).nombre() ? x + largeurs[i] - RETRAIT - largeurTexte(police, TEXTE, t) : x + RETRAIT;
                ecrire(cs, police, TEXTE, t, debut, ligne);
                ligne -= INTERLIGNE;
            }
            x += largeurs[i];
        }
        y -= hauteurDe(cellules);
        cs.setStrokingColor(TRAIT);
        cs.setLineWidth(0.5f);
        cs.moveTo(MARGE, y);
        cs.lineTo(largeur - MARGE, y);
        cs.stroke();
    }

    private static float hauteurDe(List<List<String>> cellules) {
        return cellules.stream().mapToInt(List::size).max().orElse(0) * INTERLIGNE + 2 * RETRAIT - 2;
    }

    /** Coupe chaque cellule à la largeur de sa colonne ; un mot trop long passe à la ligne au milieu. */
    private static List<List<String>> decouper(List<String> ligne, float[] largeurs, PDFont police) throws IOException {
        List<List<String>> cellules = new ArrayList<>();
        for (int i = 0; i < ligne.size(); i++) {
            float place = largeurs[i] - 2 * RETRAIT;
            List<String> morceaux = new ArrayList<>();
            if (ligne.get(i) != null) {
                for (String partie : ligne.get(i).split("\\R")) {
                    for (String t : couper(propre(partie, police), police, TEXTE, place)) {
                        while (largeurTexte(police, TEXTE, t) > place && t.length() > 1) {
                            int fin = t.length() - 1;
                            while (fin > 1 && largeurTexte(police, TEXTE, t.substring(0, fin)) > place) {
                                fin--;
                            }
                            morceaux.add(t.substring(0, fin));
                            t = t.substring(fin);
                        }
                        morceaux.add(t);
                    }
                }
            }
            // Une ligne tient toujours sur une page : un très long texte s'arrête par « … ».
            if (morceaux.size() > LIGNES_MAX) {
                morceaux = new ArrayList<>(morceaux.subList(0, LIGNES_MAX));
                morceaux.add("…");
            }
            cellules.add(morceaux);
        }
        return cellules;
    }
}
