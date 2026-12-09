package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** STK-05 (inventaire et écarts justifiés) et STK-06 (reprise de l'inventaire initial). */
class InventairesTest extends TestStockBase {

    Utilisateur gestionnaire;
    Magasin magasin;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
    }

    private long ouvrir(String nature) throws Exception {
        String corps = envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/inventaires",
                Map.of("nature", nature))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.inventaire.id")).longValue();
    }

    private ResultActions televerser(String url, String contenu) throws Exception {
        return mvc.perform(multipart(url).file(new MockMultipartFile("fichier", "reprise.csv", "text/csv",
                contenu.getBytes(StandardCharsets.UTF_8))).with(en(gestionnaire)).with(csrf()));
    }

    private ResultActions compter(long id, List<Map<String, Object>> comptages) throws Exception {
        return mvc.perform(put("/api/stock/inventaires/" + id + "/comptages").with(en(gestionnaire)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(comptages)));
    }

    @Test
    void repriseDuCatalogueEtDeLInventaireInitialParFichier() throws Exception {
        String p = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        televerser("/api/stock/articles/import", """
                ﻿code;libellé;catégorie;unité;seuil;description
                R%1$s-PAP;Papier A4 80 g;PAPIER;rame;10;"Ramette ; 500 feuilles"
                R%1$s-AGR;Agrafes 24/6;BUREAU;boîte;;
                """.formatted(p))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.crees").value(2));
        Article papier = articles.trouverParCode("R" + p + "-PAP").orElseThrow();
        assertThat(papier.getDescription()).isEqualTo("Ramette ; 500 feuilles");
        assertThat(papier.getSeuilAlerte()).isEqualTo(10);

        long id = ouvrir("REPRISE");
        televerser("/api/stock/inventaires/" + id + "/import", """
                code;quantité
                R%1$s-PAP;120
                r%1$s-agr;35
                """.formatted(p))
                .andExpect(jsonPath("$.lignes.length()").value(2))
                .andExpect(jsonPath("$.comptees").value(2));
        envoyer(gestionnaire, "/api/stock/inventaires/" + id + "/validation", Map.of())
                .andExpect(jsonPath("$.inventaire.statut").value("VALIDE"));

        assertThat(quantite(magasin, papier)).isEqualTo(120);
        assertThat(quantite(magasin, articles.trouverParCode("R" + p + "-AGR").orElseThrow())).isEqualTo(35);
        assertThat(jdbc.sql("SELECT count(*) FROM stock.mouvement WHERE inventaire_id = ? AND type = 'REPRISE'")
                .param(id).query(Long.class).single()).isEqualTo(2);

        // Une fois le magasin en service, la reprise n'est plus possible.
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/inventaires", Map.of("nature", "REPRISE"))
                .andExpect(jsonPath("$.code").value("REPRISE_IMPOSSIBLE"));
    }

    @Test
    void unFichierAvecDesErreursNEnregistreRien() throws Exception {
        String code = "IMP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        televerser("/api/stock/articles/import", """
                %s;Bon article;BUREAU;unité;0
                ;Sans code;BUREAU;unité;0
                AUTRE-%s;Catégorie inconnue;INEXISTANTE;unité;0
                SEUIL-%s;Seuil faux;BUREAU;unité;beaucoup
                """.formatted(code, code, code))
                .andExpect(jsonPath("$.code").value("FICHIER_INVALIDE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Ligne 2"),
                        org.hamcrest.Matchers.containsString("Ligne 3 : catégorie « INEXISTANTE » inconnue."),
                        org.hamcrest.Matchers.containsString("Ligne 4 : seuil « beaucoup » invalide."))));
        assertThat(articles.trouverParCode(code)).isEmpty();
    }

    @Test
    void inventairePeriodiqueAvecEcartJustifie() throws Exception {
        Article a = article(0);
        Article b = article(0);
        entrer(gestionnaire, magasin, a, 50);
        entrer(gestionnaire, magasin, b, 8);
        long id = ouvrir("PERIODIQUE");

        // Pendant l'inventaire, entrées et sorties sont suspendues.
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                "fournisseur", "F", "dateReception", java.time.LocalDate.now().toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("INVENTAIRE_EN_COURS"));

        compter(id, List.of(Map.of("articleId", a.getId(), "quantiteComptee", 47)))
                .andExpect(jsonPath("$.ecarts").value(1));
        envoyer(gestionnaire, "/api/stock/inventaires/" + id + "/validation", Map.of())
                .andExpect(jsonPath("$.code").value("INVENTAIRE_INCOMPLET"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("n'est pas compté")))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Justifiez l'écart de -3")));

        compter(id, List.of(
                Map.of("articleId", a.getId(), "quantiteComptee", 47, "justification", "3 ramettes abîmées par l'humidité"),
                Map.of("articleId", b.getId(), "quantiteComptee", 8)));
        envoyer(gestionnaire, "/api/stock/inventaires/" + id + "/validation", Map.of())
                .andExpect(jsonPath("$.inventaire.statut").value("VALIDE"));

        assertThat(quantite(magasin, a)).isEqualTo(47);
        assertThat(quantite(magasin, b)).isEqualTo(8);
        assertThat(jdbc.sql("SELECT motif FROM stock.mouvement WHERE inventaire_id = ? AND type = 'AJUSTEMENT'")
                .param(id).query(String.class).list()).containsExactly("3 ramettes abîmées par l'humidité");
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "MODIFICATION", "SUCCES")).isEqualTo(1);
        // Les entrées reprennent.
        entrer(gestionnaire, magasin, a, 3);
        assertThat(quantite(magasin, a)).isEqualTo(50);
    }

    @Test
    void unInventaireAbandonneNeChangeRienEtLibereLeMagasin() throws Exception {
        Article a = article(0);
        entrer(gestionnaire, magasin, a, 5);
        long id = ouvrir("PERIODIQUE");
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/inventaires", Map.of("nature", "PERIODIQUE"))
                .andExpect(jsonPath("$.code").value("INVENTAIRE_EN_COURS"));
        compter(id, List.of(Map.of("articleId", a.getId(), "quantiteComptee", 1, "justification", "?")));
        envoyer(gestionnaire, "/api/stock/inventaires/" + id + "/abandon", Map.of())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(gestionnaire, "/api/stock/inventaires/" + id + "/abandon", Map.of("texte", "Comptage à refaire"))
                .andExpect(jsonPath("$.inventaire.statut").value("ABANDONNE"));
        assertThat(quantite(magasin, a)).isEqualTo(5);
        compter(id, List.of(Map.of("articleId", a.getId(), "quantiteComptee", 2)))
                .andExpect(jsonPath("$.code").value("INVENTAIRE_CLOS"));
        entrer(gestionnaire, magasin, a, 1);
    }

    @Test
    void unAutreServiceNeVoitPasLInventaire() throws Exception {
        long id = ouvrir("PERIODIQUE");
        Utilisateur autre = avecRole("gest-dj", "GESTIONNAIRE_STOCK", autreDirection);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/stock/inventaires/" + id)
                .with(en(autre))).andExpect(status().isNotFound());
        envoyer(autre, "/api/stock/inventaires/" + id + "/validation", Map.of()).andExpect(status().isNotFound());
    }
}
