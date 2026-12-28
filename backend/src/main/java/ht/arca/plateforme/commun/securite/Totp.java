package ht.arca.plateforme.commun.securite;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Codes à usage unique basés sur le temps (TOTP, RFC 6238) : 6 chiffres, pas de 30 secondes,
 * HMAC-SHA1, compatibles avec Google Authenticator, Microsoft Authenticator, FreeOTP…
 */
public final class Totp {

    public static final int PAS_SECONDES = 30;
    private static final int CHIFFRES = 6;
    private static final int MODULO = 1_000_000;
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private Totp() {
    }

    /** Nouveau secret de 160 bits, encodé en Base32 (format attendu par les applications). */
    public static String nouveauSecret() {
        byte[] octets = new byte[20];
        ALEATOIRE.nextBytes(octets);
        return Base32.encoder(octets);
    }

    /** Adresse otpauth:// à présenter sous forme de code QR. */
    public static String uriConfiguration(String emetteur, String compte, String secretBase32) {
        String libelle = encoder(emetteur) + ":" + encoder(compte);
        return "otpauth://totp/" + libelle + "?secret=" + secretBase32 + "&issuer=" + encoder(emetteur)
                + "&algorithm=SHA1&digits=" + CHIFFRES + "&period=" + PAS_SECONDES;
    }

    public static long pas(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), PAS_SECONDES);
    }

    /** Code attendu pour un pas donné. */
    public static String code(String secretBase32, long pas) {
        return code(Base32.decoder(secretBase32), pas);
    }

    /** Code attendu pour un pas de temps donné (HMAC-SHA1 puis troncature dynamique, RFC 4226). */
    static String code(byte[] secret, long pas) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(pas).array());
            int decalage = h[h.length - 1] & 0x0f;
            int binaire = ((h[decalage] & 0x7f) << 24) | ((h[decalage + 1] & 0xff) << 16)
                    | ((h[decalage + 2] & 0xff) << 8) | (h[decalage + 3] & 0xff);
            return String.format("%0" + CHIFFRES + "d", binaire % MODULO);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA1 indisponible", e);
        }
    }

    /**
     * Vérifie un code en tolérant un pas d'écart (horloge du téléphone).
     *
     * @return le pas reconnu, pour refuser ensuite sa réutilisation ; vide si le code est faux
     */
    public static OptionalLong verifier(String secretBase32, String saisi, Instant maintenant) {
        if (saisi == null) {
            return OptionalLong.empty();
        }
        String code = saisi.replace(" ", "");
        if (!code.matches("\\d{" + CHIFFRES + "}")) {
            return OptionalLong.empty();
        }
        byte[] secret = Base32.decoder(secretBase32);
        long courant = pas(maintenant);
        for (long p = courant - 1; p <= courant + 1; p++) {
            if (egaliteConstante(code(secret, p), code)) {
                return OptionalLong.of(p);
            }
        }
        return OptionalLong.empty();
    }

    private static boolean egaliteConstante(String a, String b) {
        return java.security.MessageDigest.isEqual(a.getBytes(), b.getBytes());
    }

    private static String encoder(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }
}
