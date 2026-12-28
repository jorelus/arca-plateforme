package ht.arca.plateforme.commun.securite;

import java.io.ByteArrayOutputStream;

/** Encodage Base32 (RFC 4648, sans remplissage), utilisé pour les secrets TOTP. */
final class Base32 {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Base32() {
    }

    /** Encode des octets en Base32 : le tampon accumule les bits et en sort 5 à la fois, un caractère par groupe. */
    static String encoder(byte[] octets) {
        StringBuilder sb = new StringBuilder();
        int tampon = 0;
        int bits = 0;
        for (byte b : octets) {
            tampon = (tampon << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                sb.append(ALPHABET.charAt((tampon >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(ALPHABET.charAt((tampon << (5 - bits)) & 31));
        }
        return sb.toString();
    }

    /**
     * Décode un texte Base32 ; les espaces, les « = » et la casse sont ignorés, car le secret peut être recopié à la
     * main.
     */
    static byte[] decoder(String texte) {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        int tampon = 0;
        int bits = 0;
        for (char c : texte.toUpperCase().replace("=", "").replace(" ", "").toCharArray()) {
            int valeur = ALPHABET.indexOf(c);
            if (valeur < 0) {
                throw new IllegalArgumentException("Caractère Base32 invalide : " + c);
            }
            tampon = (tampon << 5) | valeur;
            bits += 5;
            if (bits >= 8) {
                sortie.write((tampon >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return sortie.toByteArray();
    }
}
