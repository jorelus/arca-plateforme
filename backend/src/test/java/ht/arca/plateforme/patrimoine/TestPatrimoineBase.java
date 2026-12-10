package ht.arca.plateforme.patrimoine;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.TestRhBase;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;

/**
 * Base des tests du module Patrimoine : l'organigramme du RH, plus un service informatique et un
 * service logistique sous la direction administrative, chacun avec son gestionnaire (D-25).
 */
public abstract class TestPatrimoineBase extends TestRhBase {

    protected Direction informatique;
    protected Direction logistique;
    protected Utilisateur parcInfo;
    protected Utilisateur patrimoine;

    protected void organigrammePatrimoine() {
        organigramme();
        informatique = creerDirection("SI", TypeDirection.SERVICE, da);
        logistique = creerDirection("SL", TypeDirection.SERVICE, da);
        parcInfo = avecRole("info", "GESTIONNAIRE_PARC_INFORMATIQUE", informatique);
        patrimoine = avecRole("logi", "GESTIONNAIRE_PATRIMOINE", logistique);
    }

    protected long categorie(String code) {
        return jdbc.sql("SELECT id FROM patrimoine.categorie WHERE code = ?").params(code).query(Long.class).single();
    }

    protected Map<String, Object> saisieBien(String codeCategorie) {
        Map<String, Object> m = new HashMap<>();
        m.put("categorieId", categorie(codeCategorie));
        m.put("designation", codeCategorie.equals("INF") ? "Ordinateur portable" : "Bureau en bois");
        m.put("marque", codeCategorie.equals("INF") ? "Dell" : null);
        m.put("modele", codeCategorie.equals("INF") ? "Latitude 5440" : null);
        m.put("numeroSerie", "SN-" + System.nanoTime());
        m.put("processeur", "Intel Core i5");
        return m;
    }

    /** Inscrit un bien par l'API et renvoie son identifiant. */
    protected long creerBien(Utilisateur u, String codeCategorie) throws Exception {
        String r = envoyer(u, "/api/patrimoine/biens", saisieBien(codeCategorie))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    /** Affecte un bien à un agent (dossier RH) et renvoie l'identifiant de l'affectation. */
    protected long affecterAgent(Utilisateur u, long bien, long agent) throws Exception {
        String r = envoyer(u, "/api/patrimoine/biens/" + bien + "/affectations", Map.of("type", "AGENT", "beneficiaireId", agent))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }
}
