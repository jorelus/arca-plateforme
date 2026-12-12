package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.AvisRhService;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Avis du matin à la RH : retours de congé et anniversaires, une seule fois par jour. */
class AvisRhTest extends TestRhBase {

    @Autowired AvisRhService avis;
    Utilisateur gestionnaire;
    Utilisateur ailleurs;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rhavis", "GESTIONNAIRE_RH", comptabilite);
        ailleurs = avecRole("rhavis2", "GESTIONNAIRE_RH", autreDirection);
    }

    @Test
    void la_rh_est_avisee_des_retours_de_conge_et_des_anniversaires_une_seule_fois() throws Exception {
        LocalDate jour = LocalDate.now(horloge);
        Utilisateur large = avecRole("rhavisl", "DIRECTEUR_RH", null);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("dateNaissance", jour.minusYears(35).toString());
        String r = envoyer(large, "/api/rh/agents", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long agentId = ((Number) JsonPath.read(r, "$.agent.id")).longValue();
        jdbc.sql("""
                INSERT INTO rh.demande_conge (agent_id, direction_id, type_conge_id, exercice, date_debut, date_fin,
                    date_reprise, jours_ouvrables, statut, saisie_par, soumise_le)
                SELECT ?, ?, id, ?, ?, ?, ?, 5, 'ACCORDEE', ?, now() FROM rh.type_conge WHERE code = 'ANNUEL'""")
                .params(agentId, comptabilite.getId(), jour.getYear(), jour.minusDays(9), jour.minusDays(3), jour,
                        large.getId())
                .update();

        avis.aviser();
        avis.aviser();

        assertThat(titres(gestionnaire, "RETOUR_CONGE")).hasSize(1).first().asString().startsWith("Retour de congé : ");
        assertThat(titres(gestionnaire, "ANNIVERSAIRE")).hasSize(1);
        assertThat(titres(ailleurs, "RETOUR_CONGE")).isEmpty();
        assertThat(titres(ailleurs, "ANNIVERSAIRE")).isEmpty();
    }

    @Test
    void ne_le_29_fevrier_on_le_fete_le_28_les_annees_ordinaires() {
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1992, 2, 29), LocalDate.of(2027, 2, 28))).isTrue();
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1992, 2, 29), LocalDate.of(2028, 2, 28))).isFalse();
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1990, 12, 12), LocalDate.of(2026, 12, 12))).isTrue();
    }

    private List<String> titres(Utilisateur u, String type) {
        return jdbc.sql("SELECT titre FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(String.class).list();
    }
}
