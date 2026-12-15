package ht.arca.plateforme.rh;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Droits à la DRH (Orelus, 11 déc.) : le gestionnaire RH demande, le DRH ou un chef de service RH
 * accepte ou refuse ; seul le DRH supprime.
 */
class DemandesModificationTest extends TestRhBase {

    Utilisateur gestionnaire, chef, drh;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_RH", null);
        chef = avecRole("chefrh", "CHEF_SERVICE_RH", null);
        drh = avecRole("drh", "DIRECTEUR_RH", null);
    }

    @Test
    void la_modification_du_gestionnaire_attend_l_accord_d_un_chef_rh() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Map<String, Object> s = saisieAgent(comptabilite);
        String matricule = JsonPath.read(mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule");
        s.put("matricule", matricule);
        // Directement : refusé.
        remplacer(gestionnaire, "/api/rh/agents/" + id, s).andExpect(status().isForbidden());

        s.put("poste", "Chef comptable");
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/demandes-modification",
                Map.of("saisie", s, "motif", "Promotion du 1er décembre")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.changements[0].champ").value("poste"))
                .andExpect(jsonPath("$.changements[0].demande").value("Chef comptable"))
                .andReturn().getResponse().getContentAsString();
        long demande = ((Number) JsonPath.read(r, "$.id")).longValue();
        // Rien n'a encore changé.
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh))).andExpect(jsonPath("$.agent.poste").value("Comptable"));
        mvc.perform(get("/api/rh/demandes-modification").with(en(chef))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + demande + ")].agentId").value((int) id));

        envoyer(chef, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ACCEPTEE"));
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andExpect(jsonPath("$.agent.poste").value("Chef comptable"));
        envoyer(chef, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", true))
                .andExpect(jsonPath("$.code").value("DEMANDE_DEJA_TRAITEE"));
    }

    @Test
    void le_validateur_peut_n_accepter_qu_une_partie_des_changements() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("matricule", JsonPath.read(mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule"));
        s.put("poste", "Chef comptable");
        s.put("adresse", "Delmas 33");
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/demandes-modification", Map.of("saisie", s))
                .andReturn().getResponse().getContentAsString();
        long demande = ((Number) JsonPath.read(r, "$.id")).longValue();
        String url = "/api/rh/demandes-modification/" + demande + "/decision";
        envoyer(drh, url, Map.of("accepter", true, "champs", java.util.List.of()))
                .andExpect(jsonPath("$.code").value("AUCUN_CHAMP"));
        envoyer(drh, url, Map.of("accepter", true, "champs", java.util.List.of("adresse")))
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"));
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andExpect(jsonPath("$.agent.adresse").value("Delmas 33"))
                .andExpect(jsonPath("$.agent.poste").value("Comptable"));
    }

    @Test
    void un_refus_demande_un_motif_et_ne_change_rien() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("matricule", JsonPath.read(mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule"));
        s.put("nom", "Autre");
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/demandes-modification", Map.of("saisie", s))
                .andReturn().getResponse().getContentAsString();
        long demande = ((Number) JsonPath.read(r, "$.id")).longValue();
        envoyer(drh, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", false))
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(drh, "/api/rh/demandes-modification/" + demande + "/decision",
                Map.of("accepter", false, "motifRefus", "Pièce justificative manquante"))
                .andExpect(jsonPath("$.statut").value("REFUSEE"));
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh))).andExpect(jsonPath("$.agent.nom").value("Pierre"));
        // Le gestionnaire ne tranche pas.
        mvc.perform(get("/api/rh/demandes-modification").with(en(gestionnaire))).andExpect(status().isForbidden());
    }

    @Test
    void seul_le_drh_supprime() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/periodes",
                Map.of("statutEmploi", "CONTRACTUEL", "dateDebut", "2020-01-01")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long periode = ((Number) JsonPath.read(r, "$.id")).longValue();
        String url = "/api/rh/agents/" + id + "/periodes/" + periode;
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url).with(en(chef))
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url).with(en(drh))
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
    }
}
