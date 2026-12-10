package ht.arca.plateforme.agrement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.agrement.service.DestinationSite;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;

/** CER-10, D-28 : chaque nuit, la liste des noms indisponibles part vers le site web. */
@Import(PublicationSiteTest.Config.class)
class PublicationSiteTest extends TestAgrementBase {

    static final AtomicReference<byte[]> RECU = new AtomicReference<>();
    static volatile RuntimeException panne;

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        DestinationSite siteDeTest() {
            return new DestinationSite() {
                @Override public String description() { return "https://site.test/api/noms"; }
                @Override public boolean configuree() { return true; }
                @Override public void envoyer(byte[] contenu, String empreinte) {
                    if (panne != null) throw panne;
                    RECU.set(contenu);
                }
            };
        }
    }

    private JsonNode publier() throws Exception {
        return lire(envoyer(agent, "/api/agrement/site-web/publications", Map.of()).andExpect(status().isOk()));
    }

    @Test
    void laListeContientLesNomsBloquesSansDonneesPersonnelles() throws Exception {
        panne = null;
        long agreee = enregistrer("Étoile " + suffixe + " Assurances S.A.", "ASSUREUR");
        long annulee = enregistrer("Annulée " + suffixe, "COURTIER");
        envoyer(agent, "/api/agrement/compagnies/" + annulee + "/annulation", Map.of("motif", "Saisie en double"))
                .andExpect(status().isOk());

        JsonNode p = publier();
        assertThat(p.get("statut").asString()).isEqualTo("REUSSIE");
        assertThat(p.get("empreinteSha256").asString()).hasSize(64);

        JsonNode liste = json.readTree(RECU.get());
        assertThat(liste.get("versionFormat").asInt()).isEqualTo(1);
        assertThat(liste.get("nombre").asInt()).isEqualTo(liste.get("noms").size());
        boolean trouvee = false;
        for (JsonNode n : liste.get("noms")) {
            assertThat(n.get("nomNormalise").asString()).doesNotContain("ANNULEE " + suffixe.toUpperCase());
            if (n.get("nomNormalise").asString().equals("ETOILE " + suffixe.toUpperCase() + " ASSURANCES")) {
                trouvee = true;
                assertThat(n.get("statut").asString()).isEqualTo("AGREEE");
                assertThat(n.has("adresse")).isFalse();
                assertThat(n.has("identifiantLegal")).isFalse();
            }
        }
        assertThat(trouvee).as("compagnie %s publiée", agreee).isTrue();
        assertThat(jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE entite_type = 'publication_site' AND entite_id = ?")
                .param(p.get("id").asString()).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void unEchecEstTraceEtSignaleAuxAgents() throws Exception {
        enregistrer("Panne " + suffixe, "ASSUREUR");
        panne = new IllegalStateException("503 Service Unavailable");
        try {
            JsonNode p = publier();
            assertThat(p.get("statut").asString()).isEqualTo("ECHEC");
            assertThat(p.get("message").asString()).contains("503");
        } finally {
            panne = null;
        }
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'ECHEC_PUBLICATION_SITE'")
                .param(agent.getId()).query(Long.class).single()).isPositive();
        JsonNode vue = lire(mvc.perform(get("/api/agrement/site-web/publications").with(en(agent))));
        assertThat(vue.get("publications").get(0).get("statut").asString()).isEqualTo("ECHEC");
    }

    @Test
    void lAgentDuGuichetNePublieRien() throws Exception {
        var guichet = avecRole("guichet", "AGENT_GUICHET_AGREMENT", dca);
        envoyer(guichet, "/api/agrement/site-web/publications", Map.of()).andExpect(status().isForbidden());
    }
}
