package ht.arca.plateforme.socle.securite;

import static org.assertj.core.api.Assertions.assertThat;

import ht.arca.plateforme.socle.TestSocleBase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/** Le jour de l'application est celui d'Haïti, même en soirée quand le serveur (en UTC) est au lendemain. */
class HorlogeHaitiTest extends TestSocleBase {

    /** L'horloge réelle, et non celle que les tests règlent. */
    @Autowired @Qualifier("horloge") private Clock horlogeReelle;

    @Test
    void en_soiree_en_haiti_aujourd_hui_n_est_pas_encore_demain() {
        Instant vingtHeures = Instant.parse("2026-12-29T01:00:00Z"); // 20 h le 28 décembre à Port-au-Prince
        assertThat(LocalDate.now(Clock.fixed(vingtHeures, horlogeReelle.getZone())))
                .isEqualTo(LocalDate.of(2026, 12, 28));
        // En heure d'été, l'écart avec l'heure universelle est de 4 heures au lieu de 5.
        Instant dernierInstant = Instant.parse("2026-07-01T03:59:59Z");
        assertThat(LocalDate.now(Clock.fixed(dernierInstant, horlogeReelle.getZone())))
                .isEqualTo(LocalDate.of(2026, 6, 30));
    }
}
