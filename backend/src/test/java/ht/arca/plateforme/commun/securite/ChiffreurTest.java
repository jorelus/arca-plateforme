package ht.arca.plateforme.commun.securite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Chiffrement et déchiffrement des secrets. */
class ChiffreurTest {

    private final Chiffreur chiffreur = new Chiffreur(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void chiffreEtDechiffre() {
        String chiffre = chiffreur.chiffrer("JBSWY3DPEHPK3PXP");
        assertThat(chiffre).doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(chiffreur.dechiffrer(chiffre)).isEqualTo("JBSWY3DPEHPK3PXP");
        // IV aléatoire : deux chiffrements du même texte diffèrent.
        assertThat(chiffreur.chiffrer("x")).isNotEqualTo(chiffreur.chiffrer("x"));
    }

    @Test
    void detecteUneAlteration() {
        byte[] octets = Base64.getDecoder().decode(chiffreur.chiffrer("secret"));
        octets[octets.length - 1] ^= 1;
        assertThatThrownBy(() -> chiffreur.dechiffrer(Base64.getEncoder().encodeToString(octets)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void exigeUneCleDe32Octets() {
        assertThatThrownBy(() -> new Chiffreur("")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new Chiffreur(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }
}
