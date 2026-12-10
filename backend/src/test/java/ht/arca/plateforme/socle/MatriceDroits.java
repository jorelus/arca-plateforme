package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.params.provider.Arguments;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Matrice des droits : pour chaque action, les rôles qui ont le droit de la faire. Chaque test
 * « rôle par rôle » la développe en un cas par couple (action, rôle) : le rôle autorisé doit
 * réussir (2xx), tous les autres doivent être refusés (403, ou 404 quand le cloisonnement cache
 * l'objet). Ajouter un rôle ou une action = ajouter une ligne ; un oubli fait échouer le test.
 */
public final class MatriceDroits {

    /** Une ligne de la matrice : une action et les rôles qui peuvent la faire. */
    public record Ligne(String action, Set<String> autorises) {
    }

    private MatriceDroits() {
    }

    /** @param autorises codes des rôles autorisés, séparés par des espaces ; vide = personne */
    public static Ligne ligne(String action, String autorises) {
        return new Ligne(action, autorises.isBlank() ? Set.of()
                : Arrays.stream(autorises.trim().split("\\s+")).collect(Collectors.toSet()));
    }

    /** Un cas de test par couple (action, rôle) : (action, rôle, autorisé ?). */
    public static Stream<Arguments> developper(List<String> roles, List<Ligne> lignes) {
        lignes.forEach(l -> assertThat(roles).as("rôles inconnus dans « %s »", l.action()).containsAll(l.autorises()));
        return lignes.stream().flatMap(l -> roles.stream()
                .map(r -> Arguments.of(l.action(), r, l.autorises().contains(r))));
    }

    /** Vérifie la réponse : réussite si autorisé, refus (403 ou 404) sinon. */
    public static void verifier(ResultActions resultat, String action, String role, boolean autorise) {
        int statut = resultat.andReturn().getResponse().getStatus();
        String corps;
        try {
            corps = resultat.andReturn().getResponse().getContentAsString();
        } catch (java.io.UnsupportedEncodingException e) {
            corps = "";
        }
        if (autorise) {
            assertThat(statut).as("%s devrait pouvoir « %s » (réponse : %s)", role, action, corps).isBetween(200, 299);
        } else {
            assertThat(statut).as("%s ne devrait pas pouvoir « %s » (réponse : %s)", role, action, corps).isIn(403, 404);
        }
    }
}
