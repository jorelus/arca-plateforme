package ht.arca.plateforme.rh;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Formulaires complets du module RH : périodes de service modifiées ou retirées, nouveaux types de congé. */
class FormulairesRhTest extends TestRhBase {

    Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rhform", "GESTIONNAIRE_RH", null);
    }

    @Test
    void une_periode_se_modifie_puis_se_retire() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Map<String, Object> p = new HashMap<>();
        p.put("statutEmploi", "CONTRACTUEL");
        p.put("dateDebut", "2020-01-01");
        p.put("dateFin", "2022-12-31");
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/periodes", p).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long periode = ((Number) JsonPath.read(r, "$.id")).longValue();
        int version = JsonPath.read(r, "$.version");

        p.put("poste", "Assistant comptable");
        remplacer(gestionnaire, "/api/rh/agents/" + id + "/periodes/" + periode + "?version=" + version, p)
                .andExpect(status().isOk()).andExpect(jsonPath("$.poste").value("Assistant comptable"));

        mvc.perform(delete("/api/rh/agents/" + id + "/periodes/" + periode).with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/rh/agents/" + id).with(en(gestionnaire)))
                .andExpect(jsonPath("$.periodes.length()").value(0));
        // Un agent sans rôle RH ne peut rien retirer.
        mvc.perform(delete("/api/rh/agents/" + id + "/periodes/" + periode)
                        .with(en(agent("simple", comptabilite))).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void la_rh_cree_un_type_de_conge() throws Exception {
        String libelle = "Congé de deuil " + UUID.randomUUID().toString().substring(0, 6);
        Map<String, Object> t = new HashMap<>();
        t.put("libelle", libelle);
        t.put("justificatifRequis", true);
        t.put("actif", true);
        t.put("plafondJours", 3);
        t.put("plafondParExercice", false);
        envoyer(gestionnaire, "/api/rh/conges/types", t).andExpect(status().isCreated())
                .andExpect(jsonPath("$.libelle").value(libelle))
                .andExpect(jsonPath("$.justificatifRequis").value(true));
        envoyer(gestionnaire, "/api/rh/conges/types", t).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TYPE_EXISTANT"));
        envoyer(agent("simple2", comptabilite), "/api/rh/conges/types", t).andExpect(status().isForbidden());
    }
}
