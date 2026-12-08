package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** STK-01 (catalogue), STK-02 (entrées), cloisonnement par service et traçabilité des mouvements. */
class CatalogueEtEntreesTest extends TestStockBase {

    Utilisateur gestionnaire;
    Magasin magasin;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
    }

    @Test
    void leGestionnaireCreeUnArticleEtLeCodeEstUnique() throws Exception {
        long bureau = categories.trouverParCode("BUREAU").orElseThrow().getId();
        String code = "STY-" + System.nanoTime() % 100000;
        Map<String, Object> saisie = Map.of("code", code.toLowerCase(), "libelle", "Stylo bille bleu",
                "categorieId", bureau, "unite", "boîte de 50", "seuilAlerte", 5);
        envoyer(gestionnaire, "/api/stock/articles", saisie)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.categorie.code").value("BUREAU"));
        envoyer(gestionnaire, "/api/stock/articles", saisie)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CODE_PRIS"));
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "CREATION", "SUCCES")).isEqualTo(1);
    }

    @Test
    void unDemandeurConsulteLeCatalogueMaisNeLeModifiePas() throws Exception {
        Utilisateur lecteur = avecRole("lecteur", "DIRECTION_GENERALE", daf);
        Article a = article(0);
        mvc.perform(get("/api/stock/articles").param("q", a.getCode()).with(en(lecteur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elements[0].id").value(a.getId()));
        envoyer(lecteur, "/api/stock/articles", Map.of("code", "X1", "libelle", "X", "categorieId", 1, "unite", "u"))
                .andExpect(status().isForbidden());
    }

    @Test
    void uneEntreeAugmenteLeStockEtSeTrace() throws Exception {
        Article a = article(0);
        Article b = article(0);
        envoyer(gestionnaire, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                "fournisseur", "Papeterie du Centre",
                "numeroBonLivraison", "BL-2026-118",
                "dateReception", LocalDate.now().minusDays(1).toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 40, "prixUnitaire", 125.50),
                        Map.of("articleId", b.getId(), "quantite", 10))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lignes.length()").value(2))
                .andExpect(jsonPath("$.lignes[0].quantiteApres").value(40))
                .andExpect(jsonPath("$.lignes[0].prixUnitaire").value(125.5))
                .andExpect(jsonPath("$.lignes[1].prixUnitaire").doesNotExist());
        entrer(gestionnaire, magasin, a, 5);

        assertThat(quantite(magasin, a)).isEqualTo(45);
        assertThat(quantite(magasin, b)).isEqualTo(10);
        mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/mouvements")
                        .param("articleId", a.getId().toString()).with(en(gestionnaire)))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.elements[0].quantite").value(5))
                .andExpect(jsonPath("$.elements[0].quantiteApres").value(45));
        mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/etat").param("q", a.getCode()).with(en(gestionnaire)))
                .andExpect(jsonPath("$[0].quantite").value(45));
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "CREATION", "SUCCES")).isEqualTo(2);
    }

    @Test
    void uneEntreeIncompleteOuDateeDansLAvenirEstRefusee() throws Exception {
        Article a = article(0);
        String url = "/api/stock/magasins/" + magasin.getId() + "/entrees";
        envoyer(gestionnaire, url, Map.of("fournisseur", "F", "dateReception", LocalDate.now().plusDays(2).toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("DATE_INVALIDE"));
        envoyer(gestionnaire, url, Map.of("fournisseur", "F", "dateReception", LocalDate.now().toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 0))))
                .andExpect(status().isBadRequest());
        envoyer(gestionnaire, url, Map.of("fournisseur", "F", "dateReception", LocalDate.now().toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 1), Map.of("articleId", a.getId(), "quantite", 2))))
                .andExpect(jsonPath("$.code").value("ARTICLE_EN_DOUBLE"));
        assertThat(quantite(magasin, a)).isZero();
    }

    @Test
    void leMagasinDUnAutreServiceEstIntrouvable() throws Exception {
        Utilisateur gestionnaireAilleurs = avecRole("gest2", "GESTIONNAIRE_STOCK", autreDirection);
        Article a = article(0);
        envoyer(gestionnaireAilleurs, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                "fournisseur", "F", "dateReception", LocalDate.now().toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 3))))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/etat").with(en(gestionnaireAilleurs)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/stock/magasins").with(en(gestionnaireAilleurs)))
                .andExpect(jsonPath("$[?(@.id == " + magasin.getId() + ")]").isEmpty());
        // L'auditeur interne, valable pour toute l'ARCA, consulte sans modifier (D-12).
        Utilisateur auditeur = creerUtilisateur(identifiantUnique("audit"), "MotDePasse-2026", false);
        attribuer(auditeur, "AUDITEUR_INTERNE", null, LocalDate.now().minusDays(1), null);
        mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/etat").with(en(auditeur))).andExpect(status().isOk());
        envoyer(auditeur, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                "fournisseur", "F", "dateReception", LocalDate.now().toString(),
                "lignes", List.of(Map.of("articleId", a.getId(), "quantite", 3))))
                .andExpect(status().isForbidden());
    }

    @Test
    void unMouvementNeSeModifieNiNeSeSupprime() throws Exception {
        Article a = article(0);
        entrer(gestionnaire, magasin, a, 4);
        assertThatThrownBy(() -> jdbc.sql("UPDATE stock.mouvement SET quantite = 400 WHERE article_id = ?")
                .param(a.getId()).update()).hasMessageContaining("ne se modifie ni ne se supprime");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM stock.mouvement WHERE article_id = ?")
                .param(a.getId()).update()).hasMessageContaining("ne se modifie ni ne se supprime");
    }

    @Test
    void lesQuantitesNePeuventPasDevenirNegativesMemeEnBase() {
        Article a = article(0);
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO stock.stock_article (article_id, magasin_id, quantite) VALUES (?, ?, -1)")
                .params(a.getId(), magasin.getId()).update()).hasMessageContaining("stock_article_non_negatif");
    }
}
