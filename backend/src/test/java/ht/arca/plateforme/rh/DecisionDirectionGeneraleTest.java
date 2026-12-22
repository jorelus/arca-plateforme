package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;

import ht.arca.plateforme.rh.service.DecisionDirectionGenerale;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Règle de la file commune DG/DGA, sans base (les décideurs à notifier sont testés avec les congés). */
class DecisionDirectionGeneraleTest {

    private final DecisionDirectionGenerale regle = new DecisionDirectionGenerale(null, null);

    private static UtilisateurConnecte compte(long id, String... roles) {
        return new UtilisateurConnecte(id, "u" + id, "U " + id, null,
                Arrays.stream(roles).map(r -> new UtilisateurConnecte.Portee(r, null, false, Set.of())).toList(),
                Set.of(), false, Instant.now(), LocalDate.now(), null);
    }

    private final UtilisateurConnecte dg = compte(1, "DIRECTION_GENERALE");
    private final UtilisateurConnecte dga = compte(2, "DGA");
    private final UtilisateurConnecte interim = compte(3, "DGA", "DIRECTION_GENERALE");
    private final UtilisateurConnecte agent = compte(4, "AGENT");

    @Test
    void le_titre_suit_le_role_du_jour_interim_compris() {
        assertThat(regle.titre(dg)).contains(Titre.DG);
        assertThat(regle.titre(dga)).contains(Titre.DGA);
        assertThat(regle.titre(interim)).contains(Titre.DG);
        assertThat(regle.titre(agent)).isEmpty();
    }

    @Test
    void le_premier_des_deux_decide_sauf_sur_sa_propre_demande() {
        assertThat(regle.peutDecider(dg, 9L, null)).isTrue();
        assertThat(regle.peutDecider(dga, 9L, null)).isTrue();
        assertThat(regle.peutDecider(agent, 9L, null)).isFalse();
        assertThat(regle.peutDecider(dga, 2L, null)).isFalse();
        assertThat(regle.peutDecider(dg, 1L, null)).isFalse();
    }

    @Test
    void la_reserve_du_dg_ecarte_le_dga() {
        assertThat(regle.peutReserver(dg, 9L, null)).isTrue();
        assertThat(regle.peutReserver(dga, 9L, null)).isFalse();
        assertThat(regle.peutReserver(dg, 9L, 1L)).isFalse();
        assertThat(regle.peutDecider(dga, 9L, 1L)).isFalse();
        assertThat(regle.peutDecider(dg, 9L, 1L)).isTrue();
        assertThat(regle.peutDecider(interim, 9L, 1L)).isTrue();
        assertThat(regle.peutLeverReserve(dg, 9L, 1L)).isTrue();
        assertThat(regle.peutLeverReserve(dga, 9L, 1L)).isFalse();
    }

    @Test
    void seul_le_dg_revient_sur_une_decision_du_dga() {
        assertThat(regle.peutReviser(dg, 9L, Titre.DGA)).isTrue();
        assertThat(regle.peutReviser(dg, 9L, Titre.DG)).isFalse();
        assertThat(regle.peutReviser(dga, 9L, Titre.DGA)).isFalse();
        assertThat(regle.peutReviser(dg, 1L, Titre.DGA)).isFalse();
    }
}
