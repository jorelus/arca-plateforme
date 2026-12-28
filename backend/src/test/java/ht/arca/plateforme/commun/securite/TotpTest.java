package ht.arca.plateforme.commun.securite;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Codes à 6 chiffres, comparés aux valeurs de référence de la RFC 6238. */
class TotpTest {

    /** Secret de l'annexe B de la RFC 6238 (SHA-1). */
    private static final String SECRET_RFC = Base32.encoder("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void reproduitLesVecteursDeLaRfc6238() {
        // Valeurs de la RFC sur 8 chiffres : on garde les 6 derniers.
        assertThat(Totp.code(SECRET_RFC, Totp.pas(Instant.ofEpochSecond(59)))).isEqualTo("287082");
        assertThat(Totp.code(SECRET_RFC, Totp.pas(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804");
        assertThat(Totp.code(SECRET_RFC, Totp.pas(Instant.ofEpochSecond(1234567890)))).isEqualTo("005924");
        assertThat(Totp.code(SECRET_RFC, Totp.pas(Instant.ofEpochSecond(2000000000)))).isEqualTo("279037");
    }

    @Test
    void accepteUnPasDEcartEtRefuseAuDela() {
        Instant t = Instant.ofEpochSecond(1_800_000_000L);
        long pas = Totp.pas(t);
        assertThat(Totp.verifier(SECRET_RFC, Totp.code(SECRET_RFC, pas - 1), t)).hasValue(pas - 1);
        assertThat(Totp.verifier(SECRET_RFC, Totp.code(SECRET_RFC, pas + 1), t)).hasValue(pas + 1);
        assertThat(Totp.verifier(SECRET_RFC, Totp.code(SECRET_RFC, pas - 3), t)).isEmpty();
    }

    @Test
    void refuseLesSaisiesMalFormees() {
        Instant t = Instant.now();
        assertThat(Totp.verifier(SECRET_RFC, null, t)).isEmpty();
        assertThat(Totp.verifier(SECRET_RFC, "12345", t)).isEmpty();
        assertThat(Totp.verifier(SECRET_RFC, "abcdef", t)).isEmpty();
    }

    @Test
    void base32AllerRetour() {
        byte[] octets = {0, 1, 2, (byte) 250, (byte) 255, 42, 7};
        assertThat(Base32.decoder(Base32.encoder(octets))).isEqualTo(octets);
        assertThat(Totp.nouveauSecret()).matches("[A-Z2-7]{32}");
    }

    @Test
    void uriCompatibleAvecLesApplications() {
        assertThat(Totp.uriConfiguration("ARCA Plateforme", "admin", "ABC"))
                .isEqualTo("otpauth://totp/ARCA%20Plateforme:admin?secret=ABC&issuer=ARCA%20Plateforme"
                        + "&algorithm=SHA1&digits=6&period=30");
    }
}
