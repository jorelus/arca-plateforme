package ht.arca.plateforme.agrement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.agrement.service.CompagnieSysadec;
import ht.arca.plateforme.agrement.service.SourceCompagnies;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;

/** CER-01 et section 8.4 : rien n'entre au registre sans l'accord d'un agent. */
@Import(RepriseSysadecTest.Config.class)
class RepriseSysadecTest extends TestAgrementBase {

    static final List<CompagnieSysadec> SYSADEC = new ArrayList<>();
    static RuntimeException panne;

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        SourceCompagnies sysadecDeTest() {
            return new SourceCompagnies() {
                @Override public String description() { return "SYSADEC de test"; }
                @Override public List<CompagnieSysadec> lire() {
                    if (panne != null) throw panne;
                    return List.copyOf(SYSADEC);
                }
            };
        }
    }

    private CompagnieSysadec sysadec(String id, String nom, String type, boolean active) {
        return new CompagnieSysadec(id, nom, null, type, null, "Port-au-Prince", null, null, active);
    }

    private JsonNode importer() throws Exception {
        return lire(envoyer(agent, "/api/agrement/sysadec/imports", Map.of()).andExpect(status().isOk()));
    }

    private JsonNode ecartDe(String sysadecId) throws Exception {
        JsonNode page = lire(mvc.perform(get("/api/agrement/sysadec/ecarts").param("taille", "200").with(en(agent))));
        for (JsonNode e : page.get("elements")) {
            if (e.get("sysadecId").asString().equals(sysadecId)) return e;
        }
        return null;
    }

    @Test
    void uneNouvelleCompagnieAttendLAccordDeLAgent() throws Exception {
        panne = null;
        SYSADEC.clear();
        SYSADEC.add(sysadec("S-" + suffixe, "Nouvelle " + suffixe + " Assurances", "Compagnie d'assurance", true));
        JsonNode lot = importer();
        assertThat(lot.get("statut").asString()).isEqualTo("REUSSI");
        assertThat(jdbc.sql("SELECT count(*) FROM agrement.compagnie WHERE sysadec_id = ?").param("S-" + suffixe)
                .query(Long.class).single()).isZero();

        JsonNode e = ecartDe("S-" + suffixe);
        assertThat(e.get("nature").asString()).isEqualTo("NOUVELLE");
        assertThat(e.get("differences").get("type_reconnu").asString()).isEqualTo("ASSUREUR");

        // Un second import ne crée pas un second écart.
        importer();
        assertThat(jdbc.sql("SELECT count(*) FROM agrement.ecart_sysadec WHERE sysadec_id = ?").param("S-" + suffixe)
                .query(Long.class).single()).isEqualTo(1);

        envoyer(agent, "/api/agrement/sysadec/ecarts/" + e.get("id").asLong() + "/acceptation", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ACCEPTE"));
        JsonNode fiche = lire(mvc.perform(get("/api/agrement/compagnies").param("q", "nouvelle " + suffixe).with(en(agent))));
        assertThat(fiche.get("total").asInt()).isEqualTo(1);
        assertThat(fiche.get("elements").get(0).get("sysadecId").asString()).isEqualTo("S-" + suffixe);
        assertThat(fiche.get("elements").get(0).get("statut").asString()).isEqualTo("AGREEE");
    }

    @Test
    void unChangementDeNomEstSignalePuisApplique() throws Exception {
        panne = null;
        SYSADEC.clear();
        SYSADEC.add(sysadec("C-" + suffixe, "Ancien " + suffixe, "COURTIER", true));
        importer();
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + ecartDe("C-" + suffixe).get("id").asLong() + "/acceptation",
                Map.of()).andExpect(status().isOk());

        SYSADEC.clear();
        SYSADEC.add(sysadec("C-" + suffixe, "Nouveau " + suffixe, "COURTIER", true));
        importer();
        JsonNode e = ecartDe("C-" + suffixe);
        assertThat(e.get("nature").asString()).isEqualTo("CHANGEMENT");
        assertThat(e.get("differences").get("raison_sociale").get("registre").asString()).isEqualTo("Ancien " + suffixe);

        // Le registre n'a pas changé tant que l'agent n'a pas accepté.
        long id = e.get("compagnieId").asLong();
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(agent)))
                .andExpect(jsonPath("$.compagnie.raisonSociale").value("Ancien " + suffixe));
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + e.get("id").asLong() + "/acceptation", Map.of())
                .andExpect(status().isOk());
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(agent)))
                .andExpect(jsonPath("$.compagnie.raisonSociale").value("Nouveau " + suffixe));
    }

    @Test
    void unEcartRejeteNeRevientPasSiRienNaChange() throws Exception {
        panne = null;
        SYSADEC.clear();
        SYSADEC.add(sysadec("R-" + suffixe, "Rejet " + suffixe, "ASSUREUR", true));
        importer();
        long id = ecartDe("R-" + suffixe).get("id").asLong();
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + id + "/rejet", Map.of()).andExpect(status().isBadRequest());
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + id + "/rejet", Map.of("motif", "Compagnie de test"))
                .andExpect(status().isOk());
        importer();
        assertThat(ecartDe("R-" + suffixe)).isNull();
    }

    @Test
    void uneFicheDejaSaisieSeRattacheAuLieuDeCreerUnDoublon() throws Exception {
        panne = null;
        long existante = enregistrer("Rattachée " + suffixe, "ASSUREUR");
        SYSADEC.clear();
        SYSADEC.add(sysadec("D-" + suffixe, "RATTACHEE " + suffixe + " S.A.", "ASSUREUR", true));
        importer();
        JsonNode e = ecartDe("D-" + suffixe);
        assertThat(e.get("differences").get("fiche_du_meme_nom").asLong()).isEqualTo(existante);
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + e.get("id").asLong() + "/acceptation", Map.of())
                .andExpect(status().isConflict());
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + e.get("id").asLong() + "/acceptation",
                Map.of("rattacherA", existante)).andExpect(status().isOk());
        mvc.perform(get("/api/agrement/compagnies/" + existante).with(en(agent)))
                .andExpect(jsonPath("$.compagnie.sysadecId").value("D-" + suffixe));
    }

    @Test
    void laRepriseGroupeeLaisseLesFichesAControler() throws Exception {
        panne = null;
        SYSADEC.clear();
        SYSADEC.add(sysadec("G1-" + suffixe, "Groupe Un " + suffixe, "ASSUREUR", true));
        SYSADEC.add(sysadec("G2-" + suffixe, "Groupe Deux " + suffixe, "Inconnu", true));
        importer();
        long g1 = ecartDe("G1-" + suffixe).get("id").asLong();
        long g2 = ecartDe("G2-" + suffixe).get("id").asLong();
        JsonNode r = lire(envoyer(agent, "/api/agrement/sysadec/ecarts/acceptation-groupee", Map.of("ids", List.of(g1, g2)))
                .andExpect(status().isOk()));
        assertThat(r.get("acceptes").asInt()).isEqualTo(1);
        assertThat(r.get("refus").get(String.valueOf(g2)).asString()).contains("type");

        long id = jdbc.sql("SELECT id FROM agrement.compagnie WHERE sysadec_id = ?").param("G1-" + suffixe)
                .query(Long.class).single();
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(agent)))
                .andExpect(jsonPath("$.compagnie.ficheControlee").value(false))
                .andExpect(jsonPath("$.actions", org.hamcrest.Matchers.hasItem("CONTROLER")));
        envoyer(agent, "/api/agrement/compagnies/" + id + "/controle", Map.of())
                .andExpect(jsonPath("$.compagnie.ficheControlee").value(true));
    }

    @Test
    void uneCompagnieInactiveDansSysadecEstSignaleeSansRetraitAutomatique() throws Exception {
        panne = null;
        SYSADEC.clear();
        SYSADEC.add(sysadec("I-" + suffixe, "Inactive " + suffixe, "ASSUREUR", true));
        importer();
        envoyer(agent, "/api/agrement/sysadec/ecarts/" + ecartDe("I-" + suffixe).get("id").asLong() + "/acceptation",
                Map.of()).andExpect(status().isOk());
        SYSADEC.clear();
        SYSADEC.add(sysadec("I-" + suffixe, "Inactive " + suffixe, "ASSUREUR", false));
        importer();
        JsonNode e = ecartDe("I-" + suffixe);
        assertThat(e.get("nature").asString()).isEqualTo("DISPARUE");
        assertThat(jdbc.sql("SELECT statut FROM agrement.compagnie WHERE sysadec_id = ?").param("I-" + suffixe)
                .query(String.class).single()).isEqualTo("AGREEE");
    }

    @Test
    void unePanneDeSysadecEstInscriteSansRienChanger() throws Exception {
        panne = new IllegalStateException("Connexion refusée");
        try {
            JsonNode lot = importer();
            assertThat(lot.get("statut").asString()).isEqualTo("ECHEC");
            assertThat(lot.get("message").asString()).contains("Connexion refusée");
        } finally {
            panne = null;
        }
    }

    @Test
    void reserveAuxAgentsHabilites() throws Exception {
        var guichet = avecRole("gui", "AGENT_GUICHET_AGREMENT", dca);
        mvc.perform(get("/api/agrement/sysadec/ecarts").with(en(guichet))).andExpect(status().isForbidden());
    }
}
