package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.domaine.Certificat;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Met en page un certificat sur une page A4, prête à imprimer (CER-04) : en-tête de l'ARCA,
 * numéro, titre et texte du modèle, date d'émission, bloc du signataire et place laissée pour la
 * signature et le sceau, apposés à la main (section 4.4). Une réimpression porte la mention
 * DUPLICATA (CER-07).
 */
@Component
public class CertificatPdf {

    private static final float MARGE = 72;
    private static final DateTimeFormatter DATE_LONGUE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH'h'mm", Locale.FRENCH);

    private final ZoneId fuseau;
    private final byte[] logo;

    public CertificatPdf(@Value("${arca.fuseau-affichage}") String fuseau) {
        this.fuseau = ZoneId.of(fuseau);
        try (InputStream in = CertificatPdf.class.getResourceAsStream("/agrement/logo-arca.png")) {
            this.logo = in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Date en toutes lettres, comme sur le certificat : « 9 décembre 2026 ». */
    public static String dateLongue(LocalDate d) {
        return d == null ? "" : (d.getDayOfMonth() == 1 ? "1er " + d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH))
                : d.format(DATE_LONGUE));
    }

    /**
     * @param duplicata vrai pour une réimpression
     * @param imprimeLe moment de l'impression (porté sur un duplicata)
     */
    public byte[] produire(Certificat c, boolean duplicata, Instant imprimeLe) {
        PDType1Font normale = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
        PDType1Font grasse = new PDType1Font(Standard14Fonts.FontName.TIMES_BOLD);
        PDType1Font italique = new PDType1Font(Standard14Fonts.FontName.TIMES_ITALIC);
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            float largeur = page.getMediaBox().getWidth();
            float hauteur = page.getMediaBox().getHeight();
            float utile = largeur - 2 * MARGE;

            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle(propre(c.getTitre(), normale) + " n° " + c.getNumero());
            info.setAuthor("Autorité de Régulation et de Contrôle des Assurances");
            info.setCreator("Plateforme de gestion interne ARCA");
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(imprimeLe.toEpochMilli());
            info.setCreationDate(cal);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                if (duplicata) {
                    filigrane(cs, largeur, hauteur);
                }
                float y = hauteur - 50;
                if (logo != null) {
                    PDImageXObject image = PDImageXObject.createFromByteArray(doc, logo, "logo");
                    float taille = 80;
                    cs.drawImage(image, (largeur - taille) / 2, y - taille, taille, taille);
                    y -= taille + 14;
                }
                y = centrer(cs, grasse, 13, "AUTORITÉ DE RÉGULATION ET DE CONTRÔLE DES ASSURANCES", largeur, y);
                y = centrer(cs, normale, 11, "(ARCA)", largeur, y - 2);
                y -= 22;
                ecrire(cs, grasse, 12, "N° " + c.getNumero(), largeur - MARGE - largeurTexte(grasse, 12, "N° " + c.getNumero()), y);
                y -= 40;
                for (String ligne : couper(propre(c.getTitre(), grasse), grasse, 20, utile)) {
                    y = centrer(cs, grasse, 20, ligne, largeur, y);
                    y -= 6;
                }
                y -= 24;
                for (String paragraphe : c.getTexte().split("\\R")) {
                    if (paragraphe.isBlank()) {
                        y -= 8;
                        continue;
                    }
                    for (String ligne : couper(propre(paragraphe, normale), normale, 13, utile)) {
                        ecrire(cs, normale, 13, ligne, MARGE, y);
                        y -= 19;
                    }
                    y -= 4;
                }
                y -= 18;
                ecrire(cs, normale, 12, "Délivré le " + dateLongue(c.getDateEmission()) + ".", MARGE, y);

                float x = largeur / 2 + 20;
                float ySignature = Math.min(y - 50, 250);
                ecrire(cs, grasse, 12, propre(c.getSignataireFonction(), grasse), x, ySignature);
                ecrire(cs, normale, 12, propre(c.getSignataireNom(), normale), x, ySignature - 90);
                ecrire(cs, italique, 9, "Signature et sceau", MARGE + 6, ySignature - 22);
                cs.setLineWidth(0.5f);
                cs.addRect(MARGE, ySignature - 100, 130, 90);
                cs.stroke();

                float yBas = 60;
                if (c.getMentionBas() != null) {
                    for (String ligne : couper(propre(c.getMentionBas(), italique), italique, 9, utile)) {
                        ecrire(cs, italique, 9, ligne, MARGE, yBas + 14);
                        yBas -= 11;
                    }
                }
                if (duplicata) {
                    String mention = "DUPLICATA imprimé le " + DATE_HEURE.format(imprimeLe.atZone(fuseau))
                            + ". L'original porte le même numéro.";
                    ecrire(cs, grasse, 9, mention, MARGE, 34);
                }
            }
            doc.save(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Production du certificat en PDF impossible", e);
        }
    }

    /** Écrit « DUPLICATA » en travers de la page, en gris transparent. */
    private static void filigrane(PDPageContentStream cs, float largeur, float hauteur) throws IOException {
        PDExtendedGraphicsState transparence = new PDExtendedGraphicsState();
        transparence.setNonStrokingAlphaConstant(0.12f);
        cs.saveGraphicsState();
        cs.setGraphicsStateParameters(transparence);
        cs.setNonStrokingColor(0.5f, 0.5f, 0.5f);
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 96);
        cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(45), largeur / 2 - 230, hauteur / 2 - 200));
        cs.showText("DUPLICATA");
        cs.endText();
        cs.restoreGraphicsState();
    }

    /** Écrit une ligne centrée et renvoie la hauteur de la ligne suivante. */
    private static float centrer(PDPageContentStream cs, PDFont police, float taille, String texte, float largeur, float y)
            throws IOException {
        String t = propre(texte, police);
        ecrire(cs, police, taille, t, (largeur - largeurTexte(police, taille, t)) / 2, y);
        return y - taille - 4;
    }

    /** Écrit un texte à une position donnée. */
    private static void ecrire(PDPageContentStream cs, PDFont police, float taille, String texte, float x, float y)
            throws IOException {
        cs.beginText();
        cs.setFont(police, taille);
        cs.newLineAtOffset(x, y);
        cs.showText(propre(texte, police));
        cs.endText();
    }

    private static float largeurTexte(PDFont police, float taille, String texte) throws IOException {
        return police.getStringWidth(propre(texte, police)) / 1000 * taille;
    }

    /** Coupe un texte en lignes qui tiennent dans la largeur ; un mot trop long reste seul sur sa ligne. */
    static List<String> couper(String texte, PDFont police, float taille, float largeurMax) throws IOException {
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
    static String propre(String texte, PDFont police) {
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
                sb.append(cp == '\t' ? " " : "?");
            }
        });
        return sb.toString();
    }
}
