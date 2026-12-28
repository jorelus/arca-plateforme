package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Contrôle et mise en forme des signatures tracées sur un écran ou une tablette (Orelus, 28 déc. 2026). */
public final class ImageSignature {

    /** Une signature tracée pèse quelques kilo-octets. */
    private static final int TAILLE_MAX = 300_000;
    private static final int COTE_MAX = 3_000;
    private static final String PREFIXE = "data:image/png;base64,";

    private ImageSignature() {
    }

    /** L'image telle que l'interface l'affiche ; {@code null} sans signature. */
    public static String enAdresse(byte[] png) {
        return png == null ? null : PREFIXE + Base64.getEncoder().encodeToString(png);
    }

    /** Image PNG tracée à l'écran ; un cadre vide n'est pas une signature. */
    public static byte[] lire(String saisie, String siAbsente) {
        ErreurMetier absente = new ErreurMetier("SIGNATURE_OBLIGATOIRE", siAbsente);
        if (saisie == null || !saisie.startsWith(PREFIXE) || saisie.length() > TAILLE_MAX * 4 / 3 + PREFIXE.length()) {
            throw absente;
        }
        try {
            byte[] octets = Base64.getDecoder().decode(saisie.substring(PREFIXE.length()));
            if (!aUnTrace(octets)) {
                throw absente;
            }
            return octets;
        } catch (IllegalArgumentException | IOException e) {
            throw absente;
        }
    }

    /** Les dimensions sont lues avant l'image : un petit fichier ne peut pas en cacher une énorme. */
    private static boolean aUnTrace(byte[] png) throws IOException {
        ImageReader lecteur = ImageIO.getImageReadersByFormatName("png").next();
        try (ImageInputStream flux = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
            lecteur.setInput(flux);
            if (lecteur.getWidth(0) > COTE_MAX || lecteur.getHeight(0) > COTE_MAX) {
                return false;
            }
            BufferedImage dessin = lecteur.read(0);
            int fond = dessin.getRGB(0, 0);
            for (int y = 0; y < dessin.getHeight(); y++) {
                for (int x = 0; x < dessin.getWidth(); x++) {
                    if (dessin.getRGB(x, y) != fond) {
                        return true;
                    }
                }
            }
            return false;
        } finally {
            lecteur.dispose();
        }
    }
}
