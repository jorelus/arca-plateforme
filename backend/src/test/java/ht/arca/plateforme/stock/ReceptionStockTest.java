package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.TestRhBase;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Réception signée des articles du stock (Orelus, 28 déc. 2026). */
class ReceptionStockTest extends TestStockBase {

    private static final String MDP = "MotDePasse-2026";

    Utilisateur demandeur, chef, directeur, gestionnaire;
    Magasin magasin;
    Article ramette;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        demandeur = avecRole("dem", "DEMANDEUR_FOURNITURES", comptabilite);
        chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        directeur = avecRole("dir", "DIRECTEUR", daf);
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
        ramette = article(0);
        entrer(gestionnaire, magasin, ramette, 20);
    }

    private static <T> T lire(org.springframework.test.web.servlet.ResultActions r, String chemin) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), chemin);
    }

    @Test
    void chaqueServiceDUneDemandeSeSigne() throws Exception {
        Number id = lire(envoyer(demandeur, "/api/stock/demandes", Map.of("magasinId", magasin.getId(), "objet", "Fournitures",
                "lignes", List.of(Map.of("articleId", ramette.getId(), "quantite", 5)))), "$.demande.id");
        String d = "/api/stock/demandes/" + id;
        envoyer(chef, d + "/validation", Map.of()).andExpect(status().isOk());
        Number ligne = lire(envoyer(directeur, d + "/validation", Map.of()).andExpect(status().isOk()), "$.lignes[0].id");
        List<Integer> services = null;
        for (int quantite : new int[] {2, 3}) {
            services = lire(envoyer(gestionnaire, d + "/service", Map.of("lignes", List.of(Map.of("ligneId", ligne, "quantite", quantite))))
                    .andExpect(status().isOk()), "$.etapes[?(@.nature == 'SERVICE')].id");
        }
        assertThat(services).hasSize(2);
        String ids = "/api/receptions/services?ids=" + services.get(0) + "," + services.get(1);
        mvc.perform(get(ids).with(en(gestionnaire))).andExpect(jsonPath("$[0].contenu").value(ramette.getLibelle() + " : 2 boîte"))
                .andExpect(jsonPath("$[1].contenu").value(ramette.getLibelle() + " : 3 boîte")).andExpect(jsonPath("$[0].remettre").value(true));
        // Le demandeur confirme le premier service depuis sa session ; une autre personne vient chercher le second.
        String un = "/api/receptions/services/" + services.get(0);
        String deux = "/api/receptions/services/" + services.get(1);
        envoyer(chef, un + "/confirmation", Map.of("signature", MDP)).andExpect(status().isNotFound());
        envoyer(demandeur, un + "/confirmation", Map.of("signature", MDP)).andExpect(status().isCreated());
        envoyer(gestionnaire, deux + "/signature", Map.of("nom", "Paul Joseph", "image", TestRhBase.dessin(true))).andExpect(status().isCreated());
        mvc.perform(get(deux + "/signature").with(en(demandeur))).andExpect(jsonPath("$.signataire").value("Paul Joseph"))
                .andExpect(jsonPath("$.exterieur").value(true));
        mvc.perform(get(ids).with(en(demandeur))).andExpect(jsonPath("$[0].signee").value(true)).andExpect(jsonPath("$[1].signee").value(true));

        // Une étape qui n'est pas un service, ou un service d'avant cette version, ne se signe pas.
        List<Integer> autres = lire(mvc.perform(get(d).with(en(gestionnaire))), "$.etapes[?(@.nature != 'SERVICE')].id");
        mvc.perform(get("/api/receptions/services?ids=" + autres.get(0)).with(en(gestionnaire))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void uneDotationSeSigneAuMagasin() throws Exception {
        Number dotation = lire(envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations", Map.of("directionId",
                comptabilite.getId(), "articleId", ramette.getId(), "quantite", 4, "periodicite", "MENSUELLE")), "$.id");
        Number remise = lire(envoyer(gestionnaire, "/api/stock/dotations/" + dotation + "/distribution", Map.of()).andExpect(status().isOk()),
                "$.distributionId");
        String url = "/api/receptions/distributions/" + remise;
        envoyer(chef, url + "/signature", Map.of("nom", "X", "image", TestRhBase.dessin(true))).andExpect(status().isNotFound());
        envoyer(gestionnaire, url + "/signature/compte", Map.of("identifiant", chef.getIdentifiant(), "motDePasse", MDP)).andExpect(status().isCreated());
        mvc.perform(get("/api/receptions/distributions?ids=" + remise).with(en(gestionnaire))).andExpect(jsonPath("$[0].signee").value(true))
                .andExpect(jsonPath("$[0].beneficiaire").value(comptabilite.getLibelle()));
        mvc.perform(get(url + "/signature").with(en(chef))).andExpect(status().isOk()).andExpect(jsonPath("$.avecCompte").value(true));
    }
}
