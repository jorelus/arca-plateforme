package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ht.arca.plateforme.rh.service.DecisionDirectionGenerale;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.depot.DelegationSignatureDepot;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.HierarchieService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Règle de la file commune DG/DGA, sans base (les décideurs à notifier sont testés avec les congés). */
class DecisionDirectionGeneraleTest {

    private static final String POUVOIR = "RH_CONGE_DECIDER";

    private final DelegationSignatureDepot delegations = mock(DelegationSignatureDepot.class);
    private final HierarchieService hierarchie = mock(HierarchieService.class);
    private final DecisionDirectionGenerale regle =
            new DecisionDirectionGenerale(null, delegations, mock(DroitsService.class), hierarchie, null);

    private static UtilisateurConnecte compte(long id, String... roles) {
        // Le DGA de ces cas a la signature du DG : ses droits contiennent alors le pouvoir (DroitsService).
        return new UtilisateurConnecte(id, "u" + id, "U " + id, null,
                Arrays.stream(roles).map(r -> new UtilisateurConnecte.Portee(r, null, false, Set.of(POUVOIR))).toList(),
                Set.of(), false, Instant.now(), LocalDate.now(), null);
    }

    private final UtilisateurConnecte dg = compte(1, "DIRECTION_GENERALE");
    private final UtilisateurConnecte dga = compte(2, "DGA");
    private final UtilisateurConnecte interim = compte(3, "DGA", "DIRECTION_GENERALE");
    private final UtilisateurConnecte agent = compte(4, "AGENT");

    @Test
    void le_titre_suit_le_role_du_jour_interim_compris() {
        assertThat(regle.titre(dg, POUVOIR)).contains(Titre.DG);
        assertThat(regle.titre(dga, POUVOIR)).contains(Titre.DGA);
        assertThat(regle.titre(interim, POUVOIR)).contains(Titre.DG);
        assertThat(regle.titre(agent, POUVOIR)).isEmpty();
    }

    @Test
    void sans_delegation_de_signature_le_dga_ne_decide_rien() {
        UtilisateurConnecte sansPouvoir = new UtilisateurConnecte(5L, "u5", "U 5", null,
                List.of(new UtilisateurConnecte.Portee("DGA", null, false, Set.of("RH_CONGE_AVIS_DGA"))), Set.of(), false,
                Instant.now(), LocalDate.now(), null);
        assertThat(regle.titre(sansPouvoir, POUVOIR)).isEmpty();
        assertThat(regle.peutDecider(sansPouvoir, POUVOIR, 9L, null)).isFalse();
        // Une affaire déléguée, pas les autres.
        assertThat(regle.titre(dga, "RH_PRET_DECIDER")).isEmpty();
        // Le DG décide déjà seul : rien à se réserver.
        assertThat(regle.peutReserver(dg, POUVOIR, 9L, null)).isFalse();
    }

    @Test
    void le_premier_des_deux_decide_sauf_sur_sa_propre_demande() {
        assertThat(regle.peutDecider(dg, POUVOIR, 9L, null)).isTrue();
        assertThat(regle.peutDecider(dga, POUVOIR, 9L, null)).isTrue();
        assertThat(regle.peutDecider(agent, POUVOIR, 9L, null)).isFalse();
        assertThat(regle.peutDecider(dga, POUVOIR, 2L, null)).isFalse();
        assertThat(regle.peutDecider(dg, POUVOIR, 1L, null)).isFalse();
    }

    @Test
    void la_reserve_du_dg_ecarte_le_dga() {
        when(delegations.delegataires(eq(POUVOIR), any())).thenReturn(List.of(2L));
        assertThat(regle.peutReserver(dg, POUVOIR, 9L, null)).isTrue();
        assertThat(regle.peutReserver(dga, POUVOIR, 9L, null)).isFalse();
        assertThat(regle.peutReserver(dg, POUVOIR, 9L, 1L)).isFalse();
        assertThat(regle.peutDecider(dga, POUVOIR, 9L, 1L)).isFalse();
        assertThat(regle.peutDecider(dg, POUVOIR, 9L, 1L)).isTrue();
        assertThat(regle.peutDecider(interim, POUVOIR, 9L, 1L)).isTrue();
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

    @Test
    void aucun_subalterne_ne_decide_pour_le_dg() {
        when(hierarchie.estLeDg(1L)).thenReturn(true);
        // Congé ou prêt du DG : personne, pas même un DG par intérim.
        for (UtilisateurConnecte u : List.of(dg, dga, interim)) {
            assertThat(regle.peutDecider(u, POUVOIR, 1L, null)).isFalse();
        }
        assertThat(regle.decideurs(POUVOIR, 1L)).isEmpty();
        // Affaire de service : le DG décide lui-même, le DGA jamais.
        String reparation = "VEHICULES_REPARATION_DECIDER";
        UtilisateurConnecte signataire = new UtilisateurConnecte(6L, "u6", "U 6", null,
                List.of(new UtilisateurConnecte.Portee("DGA", null, false, Set.of(reparation))), Set.of(), false, Instant.now(),
                LocalDate.now(), null);
        assertThat(regle.peutDecider(dg, reparation, 1L, null)).isTrue();
        assertThat(regle.peutDecider(signataire, reparation, 1L, null)).isFalse();
        assertThat(regle.peutDecider(signataire, reparation, 9L, null)).isTrue();
    }
}
