package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Inventaire : numérotation (RG-21), domaines (D-25), champs informatiques (INF-11), réforme (INF-07). */
class BiensTest extends TestPatrimoineBase {

    @BeforeEach
    void preparer() {
        organigrammePatrimoine();
    }

    @Test
    void laPlateformeNumeroteLesBiensNouveauxSansTrouParCategorieEtParAnnee() throws Exception {
        int annee = LocalDate.now(horloge).getYear();
        String n1 = numero(creerBien(parcInfo, "INF"));
        String n2 = numero(creerBien(parcInfo, "INF"));
        String m1 = numero(creerBien(patrimoine, "MOB"));
        assertThat(n1).matches("ARCA-INF-" + annee + "-\\d{4}");
        assertThat(m1).matches("ARCA-MOB-" + annee + "-\\d{4}");
        assertThat(Integer.parseInt(n2.substring(n2.length() - 4)))
                .isEqualTo(Integer.parseInt(n1.substring(n1.length() - 4)) + 1);
    }

    @Test
    void unNumeroReprisEstConserveEtNePeutServirDeuxFois() throws Exception {
        String ancien = "INV-" + UUID.randomUUID().toString().substring(0, 6);
        Map<String, Object> s = saisieBien("INF");
        s.put("numeroInventaire", ancien);
        envoyer(parcInfo, "/api/patrimoine/biens", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroInventaire").value(ancien))
                .andExpect(jsonPath("$.numeroRepris").value(true));
        s.put("numeroInventaire", ancien.toLowerCase());
        envoyer(parcInfo, "/api/patrimoine/biens", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NUMERO_PRIS"));
    }

    @Test
    void leNumeroNeChangeJamais() throws Exception {
        long id = creerBien(parcInfo, "INF");
        Map<String, Object> s = saisieBien("INF");
        s.put("numeroInventaire", "AUTRE-001");
        remplacer(parcInfo, "/api/patrimoine/biens/" + id, s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NUMERO_FIGE"));
    }

    @Test
    void chaqueGestionnaireNeGereQueSonDomaine() throws Exception {
        envoyer(patrimoine, "/api/patrimoine/biens", saisieBien("INF")).andExpect(status().isForbidden());
        envoyer(parcInfo, "/api/patrimoine/biens", saisieBien("MOB")).andExpect(status().isForbidden());
        long ordinateur = creerBien(parcInfo, "INF");
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(patrimoine))).andExpect(status().isNotFound());
        // Un bien ne change pas de domaine en changeant de catégorie.
        Map<String, Object> s = saisieBien("INF");
        s.put("categorieId", categorie("MOB"));
        remplacer(parcInfo, "/api/patrimoine/biens/" + ordinateur, s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CHANGEMENT_DOMAINE"));
    }

    @Test
    void unGestionnaireNeVoitPasLesBiensDunAutreService() throws Exception {
        long ordinateur = creerBien(parcInfo, "INF");
        Utilisateur ailleurs = avecRole("info2", "GESTIONNAIRE_PARC_INFORMATIQUE", autreDirection);
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(ailleurs))).andExpect(status().isNotFound());
        String liste = mvc.perform(get("/api/patrimoine/biens").with(en(ailleurs)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(liste).doesNotContain(numero(ordinateur));
    }

    @Test
    void lesChampsInformatiquesNeValentQuePourLeMaterielInformatique() throws Exception {
        long ordinateur = creerBien(parcInfo, "INF");
        long bureau = creerBien(patrimoine, "MOB");
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(parcInfo)))
                .andExpect(jsonPath("$.processeur").value("Intel Core i5"))
                .andExpect(jsonPath("$.champsInformatiques").value(true));
        mvc.perform(get("/api/patrimoine/biens/" + bureau).with(en(patrimoine)))
                .andExpect(jsonPath("$.processeur").doesNotExist())
                .andExpect(jsonPath("$.direction").value(logistique.getLibelle()));
    }

    @Test
    void unBienReformeResteALInventaireEtNePeutPlusEtreAffecte() throws Exception {
        long bureau = creerBien(patrimoine, "MOB");
        long agent = creerDossier(avecRole("rh", "GESTIONNAIRE_RH", null), comptabilite);
        long affectation = affecterAgent(patrimoine, bureau, agent);

        envoyer(patrimoine, "/api/patrimoine/biens/" + bureau + "/reforme", Map.of("decision", "Note DA-2026-15"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BIEN_AFFECTE"));
        envoyer(patrimoine, "/api/patrimoine/affectations/" + affectation + "/restitution", Map.of())
                .andExpect(status().isOk());
        envoyer(patrimoine, "/api/patrimoine/biens/" + bureau + "/reforme", Map.of("motif", "Cassé"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"));
        envoyer(patrimoine, "/api/patrimoine/biens/" + bureau + "/reforme",
                Map.of("decision", "Note DA-2026-15", "motif", "Pied cassé"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("REFORME"))
                .andExpect(jsonPath("$.decisionReforme").value("Note DA-2026-15"));

        envoyer(patrimoine, "/api/patrimoine/biens/" + bureau + "/affectations", Map.of("type", "AGENT", "beneficiaireId", agent))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BIEN_REFORME"));
        mvc.perform(get("/api/patrimoine/biens").param("statut", "REFORME").with(en(patrimoine)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.elements[?(@.id == " + bureau + ")]").exists());
        assertThat(jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE entite_type = 'bien' AND entite_id = ? AND action = 'DESACTIVATION'")
                .params(String.valueOf(bureau)).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void lesCategoriesSeGerentParDomaineEtGardentLeurCode() throws Exception {
        String code = "T" + (System.nanoTime() % 100000);
        envoyer(patrimoine, "/api/patrimoine/categories", Map.of("code", code, "libelle", "Serveurs", "domaine", "INFORMATIQUE"))
                .andExpect(status().isForbidden());
        String r = envoyer(parcInfo, "/api/patrimoine/categories",
                Map.of("code", code, "libelle", "Serveurs", "domaine", "INFORMATIQUE", "champsInformatiques", true))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(r, "$.id")).longValue();
        remplacer(parcInfo, "/api/patrimoine/categories/" + id, Map.of("code", "AUTRE", "libelle", "Serveurs"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CODE_FIGE"));
        remplacer(parcInfo, "/api/patrimoine/categories/" + id,
                Map.of("code", code, "libelle", "Serveurs et baies", "champsInformatiques", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.libelle").value("Serveurs et baies"));
    }

    private String numero(long id) throws Exception {
        String r = mvc.perform(get("/api/patrimoine/biens/" + id).with(en(parcInfo)))
                .andReturn().getResponse().getContentAsString();
        if (!r.contains("numeroInventaire")) {
            r = mvc.perform(get("/api/patrimoine/biens/" + id).with(en(patrimoine))).andReturn().getResponse().getContentAsString();
        }
        return JsonPath.read(r, "$.numeroInventaire");
    }
}
