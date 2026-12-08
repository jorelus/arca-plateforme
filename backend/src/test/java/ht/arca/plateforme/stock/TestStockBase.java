package ht.arca.plateforme.stock;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.TestSocleBase;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.CategorieArticleDepot;
import ht.arca.plateforme.stock.depot.MagasinDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base des tests du module Stock : un organigramme propre à chaque test (DAF, son service
 * logistique qui gère le magasin, un service demandeur ; une autre direction pour vérifier le
 * cloisonnement).
 */
public abstract class TestStockBase extends TestSocleBase {

    @Autowired protected MagasinDepot magasins;
    @Autowired protected ArticleDepot articles;
    @Autowired protected CategorieArticleDepot categories;
    @Autowired protected JsonMapper json;

    protected Direction daf;
    protected Direction logistique;
    protected Direction comptabilite;
    protected Direction autreDirection;

    protected void organigramme() {
        daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        logistique = creerDirection("SL", TypeDirection.SERVICE, daf);
        comptabilite = creerDirection("SC", TypeDirection.SERVICE, daf);
        autreDirection = creerDirection("DJ", TypeDirection.DIRECTION, dg());
    }

    protected Utilisateur agent(String prefixe, Direction rattachement) {
        Utilisateur u = creerUtilisateur(identifiantUnique(prefixe), "MotDePasse-2026", false);
        u.setDirection(rattachement);
        return utilisateurs.save(u);
    }

    /** Agent qui a le rôle donné, limité à une direction (sous-directions comprises). */
    protected Utilisateur avecRole(String prefixe, String role, Direction portee) {
        Utilisateur u = agent(prefixe, portee);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    protected Magasin magasin(Direction gestionnaire) {
        String code = "MAG-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return magasins.save(new Magasin(code, "Magasin " + code, gestionnaire.getId()));
    }

    protected Article article(int seuil) {
        String code = "ART-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return articles.save(new Article(code, "Article " + code, categories.trouverParCode("BUREAU").orElseThrow(),
                "boîte", seuil));
    }

    protected ResultActions envoyer(Utilisateur u, String url, Object corps) throws Exception {
        return mvc.perform(post(url).with(en(u)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    /** Entrée simple d'un article, par l'API. */
    protected void entrer(Utilisateur gestionnaire, Magasin m, Article a, int quantite) throws Exception {
        envoyer(gestionnaire, "/api/stock/magasins/" + m.getId() + "/entrees", java.util.Map.of(
                "fournisseur", "Papeterie du Centre",
                "dateReception", LocalDate.now().minusDays(1).toString(),
                "lignes", java.util.List.of(java.util.Map.of("articleId", a.getId(), "quantite", quantite))))
                .andExpect(status().isCreated());
    }

    protected int quantite(Magasin m, Article a) {
        return jdbc.sql("SELECT coalesce((SELECT quantite FROM stock.stock_article WHERE magasin_id = ? AND article_id = ?), 0)")
                .params(m.getId(), a.getId()).query(Integer.class).single();
    }

    protected long notificationsRecues(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
