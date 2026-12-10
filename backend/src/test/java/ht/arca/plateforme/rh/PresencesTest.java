package ht.arca.plateforme.rh;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Présences et absences : saisie, import de pointeuse, consultation (RH-03, D-36). */
class PresencesTest extends TestRhBase {

    Utilisateur rh;
    long agentA;
    long agentB;
    String matriculeA;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        rh = avecRole("rh", "GESTIONNAIRE_RH", null);
        agentA = creerDossier(rh, comptabilite);
        agentB = creerDossier(rh, comptabilite);
        matriculeA = JsonPath.read(mvc.perform(get("/api/rh/agents/" + agentA).with(en(rh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule");
    }

    private ResultActions saisir(Utilisateur u, String date, List<Map<String, Object>> lignes) throws Exception {
        return remplacer(u, "/api/rh/presences", Map.of("date", date, "lignes", lignes));
    }

    private static Map<String, Object> ligne(long agent, String statut, String arrivee, String motif) {
        Map<String, Object> m = new HashMap<>(Map.of("agentId", agent, "statut", statut));
        if (arrivee != null) {
            m.put("heureArrivee", arrivee);
        }
        if (motif != null) {
            m.put("motif", motif);
        }
        return m;
    }

    @Test
    void la_rh_saisit_la_feuille_du_jour_et_le_chef_la_consulte() throws Exception {
        saisir(rh, "2026-12-07", List.of(ligne(agentA, "PRESENT", "07:55", null),
                ligne(agentB, "ABSENCE_JUSTIFIEE", null, "Certificat médical"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.enregistrees").value(2));
        Utilisateur chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        mvc.perform(get("/api/rh/presences").param("date", "2026-12-07").param("directionId", comptabilite.getId().toString())
                        .with(en(chef)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.agentId == " + agentB + ")].presence.statut").value("ABSENCE_JUSTIFIEE"));
        // Le chef consulte, mais ne saisit pas.
        saisir(chef, "2026-12-07", List.of(ligne(agentA, "RETARD", "09:00", null))).andExpect(status().isForbidden());
        // Un chef d'un autre service ne voit pas ces agents.
        mvc.perform(get("/api/rh/presences").param("date", "2026-12-07")
                        .with(en(avecRole("chef2", "CHEF_SERVICE", autreDirection))))
                .andExpect(jsonPath("$[?(@.agentId == " + agentA + ")]").isEmpty());
    }

    @Test
    void une_absence_justifiee_a_un_motif_et_pas_d_heure() throws Exception {
        saisir(rh, "2026-12-07", List.of(ligne(agentA, "ABSENCE_JUSTIFIEE", null, null)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        saisir(rh, "2026-12-07", List.of(ligne(agentA, "ABSENCE_NON_JUSTIFIEE", "08:00", null)))
                .andExpect(status().isUnprocessableContent());
        saisir(rh, LocalDate.now().plusDays(3).toString(), List.of(ligne(agentA, "PRESENT", "08:00", null)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void l_import_de_pointeuse_classe_les_retards_et_se_fait_en_tout_ou_rien() throws Exception {
        String bon = "matricule;date;arrivee;depart\n" + matriculeA + ";2026-12-08;07:50;16:00\n"
                + matriculeA + ";09/12/2026;08:40;16:05\n";
        mvc.perform(multipart("/api/rh/presences/import")
                        .file(new MockMultipartFile("fichier", "pointeuse.csv", "text/csv", bon.getBytes(StandardCharsets.UTF_8)))
                        .with(en(rh)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.creees").value(2));
        mvc.perform(get("/api/rh/agents/" + agentA + "/presences").param("du", "2026-12-08").param("au", "2026-12-09")
                        .with(en(rh)))
                .andExpect(jsonPath("$[0].statut").value("PRESENT"))
                .andExpect(jsonPath("$[1].statut").value("RETARD"))
                .andExpect(jsonPath("$[1].source").value("POINTEUSE"));

        String mauvais = matriculeA + ";2026-12-10;07:50;\nINCONNU-99;2026-12-10;07:50;16:00\n";
        mvc.perform(multipart("/api/rh/presences/import")
                        .file(new MockMultipartFile("fichier", "p.csv", "text/csv", mauvais.getBytes(StandardCharsets.UTF_8)))
                        .with(en(rh)).with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("INCONNU-99")));
        mvc.perform(get("/api/rh/agents/" + agentA + "/presences").param("du", "2026-12-10").param("au", "2026-12-10")
                        .with(en(rh)))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void le_recapitulatif_du_mois_compte_presences_absences_et_conges() throws Exception {
        saisir(rh, "2026-11-02", List.of(ligne(agentA, "PRESENT", "08:00", null)));
        saisir(rh, "2026-11-03", List.of(ligne(agentA, "ABSENCE_NON_JUSTIFIEE", null, null)));
        mvc.perform(get("/api/rh/presences/recapitulatif").param("mois", "2026-11").with(en(rh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.agentId == " + agentA + ")].jours.PRESENT").value(1))
                .andExpect(jsonPath("$[?(@.agentId == " + agentA + ")].jours.ABSENCE_NON_JUSTIFIEE").value(1))
                // Novembre 2026 : 21 jours de semaine, moins la Toussaint (dimanche) et les 2 et 18 novembre.
                .andExpect(jsonPath("$[?(@.agentId == " + agentA + ")].joursOuvrables").value(19));
    }

    @Test
    void ni_la_dg_ni_un_agent_ordinaire_ne_consultent_les_presences() throws Exception {
        for (Utilisateur u : List.of(avecRole("dg", "DIRECTION_GENERALE", null), administrateur(), agent("x", comptabilite))) {
            mvc.perform(get("/api/rh/presences").param("date", "2026-12-07").with(en(u))).andExpect(status().isForbidden());
            mvc.perform(get("/api/rh/agents/" + agentA + "/presences").param("du", "2026-12-01").param("au", "2026-12-31")
                    .with(en(u))).andExpect(status().isNotFound());
        }
    }
}
