package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Demandes d'intervention (INF-05, D-22) et maintenances (INF-06). */
class InterventionsTest extends TestPatrimoineBase {

    Utilisateur employe;
    long ordinateur;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        Utilisateur rh = avecRole("rh", "GESTIONNAIRE_RH", null);
        employe = agent("employe", comptabilite);
        long dossier = creerDossier(rh, comptabilite);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", employe.getId())).andExpect(status().isOk());
        ordinateur = creerBien(parcInfo, "INF");
        affecterAgent(parcInfo, ordinateur, dossier);
    }

    @Test
    void lAgentSignaleUnePanneSurSonBienEtLeServiceInformatiqueLaTraite() throws Exception {
        long id = demande(employe, Map.of("bienId", ordinateur, "objet", "L'écran reste noir", "urgente", true));
        assertThat(notifications(parcInfo, "INTERVENTION_DEMANDEE")).isEqualTo(1);
        assertThat(notifications(patrimoine, "INTERVENTION_DEMANDEE")).isZero();

        mvc.perform(get("/api/patrimoine/interventions").with(en(parcInfo)))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].domaine").value("INFORMATIQUE"));
        String fileLogistique = mvc.perform(get("/api/patrimoine/interventions").with(en(patrimoine)))
                .andReturn().getResponse().getContentAsString();
        assertThat(fileLogistique).doesNotContain("\"id\":" + id + ",");

        envoyer(parcInfo, "/api/patrimoine/interventions/" + id + "/prise-en-charge", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("EN_COURS"));
        envoyer(employe, "/api/patrimoine/interventions/" + id + "/annulation", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_PRISE_EN_CHARGE"));
        envoyer(parcInfo, "/api/patrimoine/interventions/" + id + "/resolution", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"));
        envoyer(parcInfo, "/api/patrimoine/interventions/" + id + "/resolution", Map.of("texte", "Câble remplacé"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("RESOLUE"));

        assertThat(notifications(employe, "INTERVENTION_PRISE_EN_CHARGE")).isEqualTo(1);
        assertThat(notifications(employe, "INTERVENTION_RESOLUE")).isEqualTo(1);
        mvc.perform(get("/api/patrimoine/mes-interventions").with(en(employe)))
                .andExpect(jsonPath("$[0].resolution").value("Câble remplacé"));
    }

    @Test
    void unAgentNeSignalePasUnePanneSurLeBienDUnAutre() throws Exception {
        envoyer(agent("voisin", comptabilite), "/api/patrimoine/interventions", Map.of("bienId", ordinateur, "objet", "Panne"))
                .andExpect(status().isNotFound());
    }

    @Test
    void uneDemandeSansBienVaAuDomaineChoisiEtSeRetireTantQuElleEstOuverte() throws Exception {
        envoyer(employe, "/api/patrimoine/interventions", Map.of("objet", "Chaise cassée"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DOMAINE_OBLIGATOIRE"));
        long id = demande(employe, Map.of("domaine", "LOGISTIQUE", "objet", "Chaise cassée"));
        assertThat(notifications(patrimoine, "INTERVENTION_DEMANDEE")).isEqualTo(1);
        mvc.perform(get("/api/patrimoine/interventions/" + id).with(en(parcInfo))).andExpect(status().isNotFound());
        envoyer(employe, "/api/patrimoine/interventions/" + id + "/annulation", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULEE"));
    }

    @Test
    void uneMaintenanceEnCoursMetLeBienEnReparation() throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/maintenances",
                Map.of("nature", "CORRECTIVE", "description", "Remplacement du disque", "prestataire", "Atelier externe"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long maintenance = ((Number) JsonPath.read(r, "$.id")).longValue();
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(parcInfo))).andExpect(jsonPath("$.statut").value("EN_REPARATION"));

        envoyer(parcInfo, "/api/patrimoine/maintenances/" + maintenance + "/fin", Map.of("cout", 4500))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dateFin").exists());
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(parcInfo))).andExpect(jsonPath("$.statut").value("EN_SERVICE"));
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur + "/maintenances").with(en(parcInfo)))
                .andExpect(jsonPath("$[0].cout").value(4500));
        envoyer(patrimoine, "/api/patrimoine/biens/" + ordinateur + "/maintenances",
                Map.of("nature", "PREVENTIVE", "description", "Nettoyage")).andExpect(status().isNotFound());
    }

    private long demande(Utilisateur u, Map<String, Object> corps) throws Exception {
        String r = envoyer(u, "/api/patrimoine/interventions", corps).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
