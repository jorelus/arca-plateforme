package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** D-47, D-50, STK-08, RG-28 : dotations régulières d'eau et gallons consignés. */
class EauTest extends TestStockBase {

    Utilisateur gestionnaire, demandeur;
    Magasin magasin;
    Article gallon, bouteille;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        demandeur = avecRole("dem", "DEMANDEUR_FOURNITURES", comptabilite);
        magasin = magasin(logistique);
        gallon = article(0);
        gallon.setConsigne(true);
        gallon.setMontantConsigne(new java.math.BigDecimal("150.00"));
        gallon = articles.save(gallon);
        bouteille = article(0);
    }

    private long dotation(Article a, int quantite, String periodicite) throws Exception {
        String corps = envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations", Map.of(
                "directionId", comptabilite.getId(), "articleId", a.getId(), "quantite", quantite,
                "periodicite", periodicite))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.id")).longValue();
    }

    @Test
    void uneDotationSeRemetUneFoisParPeriodeSansValidation() throws Exception {
        entrer(gestionnaire, magasin, bouteille, 30);
        long id = dotation(bouteille, 12, "MENSUELLE");
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations", Map.of(
                "directionId", comptabilite.getId(), "articleId", bouteille.getId(), "quantite", 3,
                "periodicite", "HEBDOMADAIRE"))
                .andExpect(jsonPath("$.code").value("DOTATION_EXISTANTE"));

        // Le demandeur ne distribue pas ; il ne voit pas non plus les dotations du magasin.
        envoyer(demandeur, "/api/stock/dotations/" + id + "/distribution", Map.of()).andExpect(status().isForbidden());
        envoyer(gestionnaire, "/api/stock/dotations/" + id + "/distribution", Map.of("quantite", 13))
                .andExpect(jsonPath("$.code").value("QUANTITE_INVALIDE"));

        String periode = String.format("%d-%02d", LocalDate.now().getYear(), LocalDate.now().getMonthValue());
        envoyer(gestionnaire, "/api/stock/dotations/" + id + "/distribution", Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode").value(periode))
                .andExpect(jsonPath("$.quantiteRemise").value(12))
                .andExpect(jsonPath("$.enStock").value(18));
        assertThat(quantite(magasin, bouteille)).isEqualTo(18);
        envoyer(gestionnaire, "/api/stock/dotations/" + id + "/distribution", Map.of())
                .andExpect(jsonPath("$.code").value("DEJA_DISTRIBUEE"));

        long sorties = jdbc.sql("""
                SELECT count(*) FROM stock.mouvement WHERE article_id = ? AND type = 'SORTIE'
                AND direction_beneficiaire_id = ? AND distribution_dotation_id IS NOT NULL""")
                .params(bouteille.getId(), comptabilite.getId()).query(Long.class).single();
        assertThat(sorties).isEqualTo(1);
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "MODIFICATION", "SUCCES")).isEqualTo(1);
    }

    @Test
    void laDistributionGroupeeSignaleLeStockInsuffisant() throws Exception {
        entrer(gestionnaire, magasin, bouteille, 5);
        long petite = dotation(bouteille, 4, "HEBDOMADAIRE");
        Map<String, Object> saisie = new HashMap<>(Map.of("directionId", logistique.getId(),
                "articleId", bouteille.getId(), "quantite", 4, "periodicite", "HEBDOMADAIRE"));
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations", saisie)
                .andExpect(status().isCreated());

        // 5 en stock pour deux dotations de 4 : l'une est remise, l'autre signalée.
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations/distribution", Map.of())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.resultat == 'DISTRIBUEE')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.resultat == 'STOCK_INSUFFISANT')]", hasSize(1)));
        assertThat(quantite(magasin, bouteille)).isEqualTo(1);
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/dotations/distribution", Map.of())
                .andExpect(jsonPath("$[?(@.resultat == 'DEJA_DISTRIBUEE')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.resultat == 'STOCK_INSUFFISANT')]", hasSize(1)));

        // Une dotation suspendue ne se distribue plus.
        String vue = mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/dotations").with(en(gestionnaire)))
                .andReturn().getResponse().getContentAsString();
        List<Number> versions = JsonPath.read(vue, "$[?(@.id == " + petite + ")].version");
        int version = versions.get(0).intValue();
        mvc.perform(put("/api/stock/dotations/" + petite).with(en(gestionnaire)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantite", 6, "periodicite", "MENSUELLE",
                                "actif", false, "version", version))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false))
                .andExpect(jsonPath("$.quantite").value(6));
        envoyer(gestionnaire, "/api/stock/dotations/" + petite + "/distribution", Map.of())
                .andExpect(jsonPath("$.code").value("DOTATION_SUSPENDUE"));
    }

    @Test
    void lesGallonsConsignesSontSuivisJusquAuRetourDesVides() throws Exception {
        entrer(gestionnaire, magasin, gallon, 10);
        long id = dotation(gallon, 6, "MENSUELLE");
        envoyer(gestionnaire, "/api/stock/dotations/" + id + "/distribution", Map.of()).andExpect(status().isOk());

        String url = "/api/stock/magasins/" + magasin.getId() + "/consignes";
        String g = "$[?(@.articleId == " + gallon.getId() + ")]";
        mvc.perform(get(url).with(en(gestionnaire)))
                .andExpect(jsonPath("$[?(@.articleId == " + bouteille.getId() + ")]").isEmpty())
                .andExpect(jsonPath(g + ".recus").value(10))
                .andExpect(jsonPath(g + ".pleinsEnStock").value(4))
                .andExpect(jsonPath(g + ".videsARendre").value(6))
                .andExpect(jsonPath(g + ".consigneDetenue").value(1500.0));

        Map<String, Object> retour = new HashMap<>(Map.of("articleId", gallon.getId(), "quantite", 7,
                "fournisseur", "Culligan", "dateRetour", LocalDate.now().toString()));
        // RG-28 : on ne rend pas plus de vides qu'il n'y en a.
        envoyer(gestionnaire, url + "/retours", retour).andExpect(jsonPath("$.code").value("TROP_DE_VIDES"));
        retour.put("quantite", 6);
        retour.put("reference", "BR-118");
        envoyer(demandeur, url + "/retours", retour).andExpect(status().isForbidden());
        envoyer(gestionnaire, url + "/retours", retour)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("BR-118"));
        mvc.perform(get(url).with(en(gestionnaire)))
                .andExpect(jsonPath(g + ".rendus").value(6))
                .andExpect(jsonPath(g + ".detenus").value(4))
                .andExpect(jsonPath(g + ".videsARendre").value(0));
        mvc.perform(get(url + "/retours").with(en(gestionnaire)))
                .andExpect(jsonPath("$.elements[0].quantite").value(6));

        retour.put("articleId", bouteille.getId());
        retour.put("quantite", 1);
        envoyer(gestionnaire, url + "/retours", retour).andExpect(jsonPath("$.code").value("NON_CONSIGNE"));
    }

    @Test
    void leCatalogueMarqueLesContenantsConsignes() throws Exception {
        Utilisateur admin = avecRole("cat", "GESTIONNAIRE_STOCK", logistique);
        long eau = categories.trouverParCode("EAU").orElseThrow().getId();
        String suffixe = java.util.UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        envoyer(admin, "/api/stock/articles", Map.of("code", "GAL-" + suffixe, "libelle", "Gallon d'eau 5 gal",
                "categorieId", eau, "unite", "gallon", "consigne", true, "montantConsigne", 150))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.consigne").value(true))
                .andExpect(jsonPath("$.montantConsigne").value(150));
        envoyer(admin, "/api/stock/articles", Map.of("code", "BT-" + suffixe, "libelle", "Bouteille d'eau",
                "categorieId", eau, "unite", "caisse", "montantConsigne", 10))
                .andExpect(jsonPath("$.consigne").value(false))
                .andExpect(jsonPath("$.montantConsigne").isEmpty());
    }
}
