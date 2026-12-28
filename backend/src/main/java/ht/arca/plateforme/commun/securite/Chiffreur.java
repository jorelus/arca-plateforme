package ht.arca.plateforme.commun.securite;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiffrement symétrique AES-256-GCM des secrets stockés en base (par exemple le secret TOTP).
 * Format stocké : Base64(IV de 12 octets || texte chiffré + étiquette).
 */
public class Chiffreur {

    private static final int TAILLE_IV = 12;
    private static final int TAILLE_ETIQUETTE_BITS = 128;

    private final SecretKeySpec cle;
    private final SecureRandom aleatoire = new SecureRandom();

    /** @param cleBase64 clé de 32 octets encodée en Base64 */
    public Chiffreur(String cleBase64) {
        if (cleBase64 == null || cleBase64.isBlank()) {
            throw new IllegalStateException(
                    "La clé de chiffrement (arca.securite.cle-chiffrement / ARCA_CLE_CHIFFREMENT) est absente.");
        }
        byte[] octets = Base64.getDecoder().decode(cleBase64.trim());
        if (octets.length != 32) {
            throw new IllegalStateException("La clé de chiffrement doit faire 32 octets (256 bits).");
        }
        this.cle = new SecretKeySpec(octets, "AES");
    }

    /**
     * Chiffre un texte. Le vecteur d'initialisation, tiré au hasard à chaque appel, est rangé devant le texte
     * chiffré.
     */
    public String chiffrer(String clair) {
        try {
            byte[] iv = new byte[TAILLE_IV];
            aleatoire.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, cle, new GCMParameterSpec(TAILLE_ETIQUETTE_BITS, iv));
            byte[] chiffre = c.doFinal(clair.getBytes(StandardCharsets.UTF_8));
            byte[] tout = new byte[iv.length + chiffre.length];
            System.arraycopy(iv, 0, tout, 0, iv.length);
            System.arraycopy(chiffre, 0, tout, iv.length, chiffre.length);
            return Base64.getEncoder().encodeToString(tout);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Échec du chiffrement", e);
        }
    }

    /**
     * Déchiffre un texte produit par {@link #chiffrer} ; échoue si la clé est mauvaise ou si la donnée a été altérée.
     */
    public String dechiffrer(String stocke) {
        try {
            byte[] tout = Base64.getDecoder().decode(stocke);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, cle, new GCMParameterSpec(TAILLE_ETIQUETTE_BITS, tout, 0, TAILLE_IV));
            byte[] clair = c.doFinal(tout, TAILLE_IV, tout.length - TAILLE_IV);
            return new String(clair, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Échec du déchiffrement (clé incorrecte ou donnée altérée)", e);
        }
    }
}
