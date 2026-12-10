package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.CategorieArticleDepot;
import ht.arca.plateforme.stock.depot.MagasinDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Pièces de rechange (INF-06) : le gestionnaire du parc les demande depuis la maintenance, le
 * gestionnaire de stock les sert (décision d'Orelus, 10 déc.) ; la sortie passe par le Stock.
 */
class PiecesMaintenanceTest extends TestPatrimoineBase {

    @Autowired MagasinDepot magasins;
    @Autowired ArticleDepot articles;
    @Autowired CategorieArticleDepot categoriesArticles;

    Magasin magasin;
    Utilisateur magasinier;
    Article disque;
    long maintenance;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        magasin = magasins.findFirstByActifTrueOrderById()
                .orElseGet(() -> magasins.save(new Magasin("MAG-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                        "Magasin principal", logistique.getId())));
        Direction proprietaire = directions.findById(magasin.getDirectionId()).orElseThrow();
        magasinier = avecRole("mag", "GESTIONNAIRE_STOCK", proprietaire);
        disque = articles.save(new Article("ART-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                "Disque SSD 512 Go", categoriesArticles.trouverParCode("BUREAU").orElseThrow(), "pièce", 0));
        envoyer(magasinier, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                "fournisseur", "Informatique Plus", "dateReception", LocalDate.now().minusDays(1).toString(),
                "lignes", List.of(Map.of("articleId", disque.getId(), "quantite", 3)))).andExpect(status().isCreated());
        long ordinateur = creerBien(parcInfo, "INF");
        String r = envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/maintenances",
                Map.of("nature", "CORRECTIVE", "description", "Disque en panne")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        maintenance = ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    @Test
    void leMagasinierSertLaPieceEtLeStockDiminue() throws Exception {
        long piece = demander(2);
        assertThat(notifications(magasinier, "PIECE_A_SERVIR")).isEqualTo(1);
        envoyer(parcInfo, "/api/patrimoine/pieces/" + piece + "/service", Map.of()).andExpect(status().isForbidden());

        mvc.perform(get("/api/patrimoine/pieces-a-servir").with(en(magasinier)))
                .andExpect(jsonPath("$[?(@.id == " + piece + ")].article").value("Disque SSD 512 Go"));
        envoyer(magasinier, "/api/patrimoine/pieces/" + piece + "/service", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("SERVIE"))
                .andExpect(jsonPath("$.quantiteServie").value(2));
        assertThat(quantite()).isEqualTo(1);
        assertThat(notifications(parcInfo, "PIECE_SERVIE")).isEqualTo(1);
        envoyer(magasinier, "/api/patrimoine/pieces/" + piece + "/service", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_TRAITEE"));
        mvc.perform(get("/api/patrimoine/maintenances/" + maintenance + "/pieces").with(en(parcInfo)))
                .andExpect(jsonPath("$[0].statut").value("SERVIE"));
    }

    @Test
    void leStockNeDevientJamaisNegatifEtUnRefusEstMotive() throws Exception {
        long piece = demander(5);
        envoyer(magasinier, "/api/patrimoine/pieces/" + piece + "/service", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("STOCK_INSUFFISANT"));
        envoyer(magasinier, "/api/patrimoine/pieces/" + piece + "/refus", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"));
        envoyer(magasinier, "/api/patrimoine/pieces/" + piece + "/refus", Map.of("texte", "Commande en cours"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("REFUSEE"));
        assertThat(quantite()).isEqualTo(3);
        assertThat(notifications(parcInfo, "PIECE_REFUSEE")).isEqualTo(1);
    }

    private long demander(int quantite) throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/maintenances/" + maintenance + "/pieces",
                Map.of("articleId", disque.getId(), "quantite", quantite)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private int quantite() {
        return jdbc.sql("SELECT quantite FROM stock.stock_article WHERE magasin_id = ? AND article_id = ?")
                .params(magasin.getId(), disque.getId()).query(Integer.class).single();
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
