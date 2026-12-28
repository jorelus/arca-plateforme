package ht.arca.plateforme.agrement.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Signature des envois au site web public. */
class SiteWebClientTest {

    @Test
    void laSignatureEstUnHmacSha256DuCorps() {
        // Valeur de référence : RFC 4231, cas n° 2.
        assertThat(SiteWebClient.signature("what do ya want for nothing?".getBytes(StandardCharsets.UTF_8), "Jefe"))
                .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
    }
}
