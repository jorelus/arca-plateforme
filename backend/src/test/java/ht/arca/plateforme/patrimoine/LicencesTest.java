package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.patrimoine.service.EcheanceService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Logiciels et licences (INF-03, RG-23), échéances et alertes (INF-04). */
class LicencesTest extends TestPatrimoineBase {

    @Autowired EcheanceService echeances;

    @BeforeEach
    void preparer() {
        organigrammePatrimoine();
    }

    @Test
    void lesPostesUtilisesNeDepassentJamaisLesPostesAchetes() throws Exception {
        long licence = licence(2, null);
        long p1 = poste(licence, creerBien(parcInfo, "INF"));
        poste(licence, creerBien(parcInfo, "INF"));
        long troisieme = creerBien(parcInfo, "INF");
        envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("bienId", troisieme))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("POSTES_EPUISES"));

        Map<String, Object> s = saisieLicence(1, null);
        remplacer(parcInfo, "/api/patrimoine/licences/" + licence, s)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("POSTES_INSUFFISANTS"));

        envoyer(parcInfo, "/api/patrimoine/postes-licence/" + p1 + "/liberation", Map.of()).andExpect(status().isOk());
        envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("bienId", troisieme))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/patrimoine/licences/" + licence).with(en(parcInfo)))
                .andExpect(jsonPath("$.postesUtilises").value(2)).andExpect(jsonPath("$.postesPris.length()").value(2));
        // La liste donne aussi les postes pris : la page des licences les affiche.
        mvc.perform(get("/api/patrimoine/licences").with(en(parcInfo)))
                .andExpect(jsonPath("$[?(@.id == " + licence + ")].postesPris.length()").value(2));
    }

    @Test
    void uneLicenceSeDonneAUnPosteInformatiqueOuAUnAgent() throws Exception {
        long licence = licence(5, null);
        envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("bienId", creerBien(patrimoine, "MOB")))
                .andExpect(status().isNotFound());
        long agent = creerDossier(avecRole("rh", "DIRECTEUR_RH", null), comptabilite);
        envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("agentId", agent))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.titulaire").exists());
        envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("agentId", agent))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_ATTRIBUEE"));
    }

    @Test
    void unAbonnementAUneDateDExpirationEtLesLicencesSontAuServiceInformatique() throws Exception {
        Map<String, Object> s = saisieLicence(3, null);
        s.put("type", "ABONNEMENT");
        envoyer(parcInfo, "/api/patrimoine/licences", s)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("EXPIRATION_OBLIGATOIRE"));
        envoyer(patrimoine, "/api/patrimoine/licences", saisieLicence(3, null)).andExpect(status().isForbidden());
    }

    @Test
    void lesEcheancesProchesSontListeesEtAlerteesUneSeuleFois() throws Exception {
        LocalDate aujourdhui = LocalDate.now(horloge);
        Map<String, Object> b = saisieBien("INF");
        b.put("dateAchat", aujourdhui.minusYears(1).toString());
        b.put("finGarantie", aujourdhui.plusDays(10).toString());
        String r = envoyer(parcInfo, "/api/patrimoine/biens", b).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String numero = JsonPath.read(r, "$.numeroInventaire");
        licence(1, aujourdhui.plusDays(5));

        mvc.perform(get("/api/patrimoine/echeances").with(en(parcInfo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.reference == '" + numero + "')].joursRestants").value(10))
                .andExpect(jsonPath("$[?(@.nature == 'LICENCE' && @.joursRestants == 5)]").exists());
        // La logistique ne voit pas les échéances du matériel informatique.
        String vueLogistique = mvc.perform(get("/api/patrimoine/echeances").with(en(patrimoine)))
                .andReturn().getResponse().getContentAsString();
        assertThat(vueLogistique).doesNotContain(numero);

        echeances.alerter();
        echeances.alerter();
        assertThat(notifications("GARANTIE_PROCHE")).isEqualTo(1);
        assertThat(notifications("LICENCE_PROCHE")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'GARANTIE_PROCHE'")
                .params(patrimoine.getId()).query(Long.class).single()).isZero();
    }

    private long notifications(String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(parcInfo.getId(), type).query(Long.class).single();
    }

    private long logiciel() throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/logiciels", Map.of("nom", "Suite bureautique " + System.nanoTime(), "editeur", "Éditeur"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private long logicielId;

    private Map<String, Object> saisieLicence(int postes, LocalDate expiration) throws Exception {
        if (logicielId == 0) {
            logicielId = logiciel();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("logicielId", logicielId);
        m.put("type", expiration == null ? "PERPETUELLE" : "ABONNEMENT");
        m.put("postes", postes);
        m.put("reference", "CTR-" + System.nanoTime());
        if (expiration != null) {
            m.put("dateExpiration", expiration.toString());
        }
        return m;
    }

    private long licence(int postes, LocalDate expiration) throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/licences", saisieLicence(postes, expiration))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private long poste(long licence, long bien) throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/licences/" + licence + "/postes", Map.of("bienId", bien))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }
}
