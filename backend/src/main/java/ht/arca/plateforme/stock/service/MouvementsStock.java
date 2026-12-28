package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.stock.depot.MouvementDepot;
import ht.arca.plateforme.stock.depot.StockArticleDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.Mouvement;
import ht.arca.plateforme.stock.domaine.StockArticle;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seul point de passage des changements de quantité. Chaque variation :
 * <ul>
 *   <li>verrouille la ligne de stock de l'article jusqu'à la fin de la transaction ;</li>
 *   <li>refuse un stock négatif (RG-14) ;</li>
 *   <li>inscrit un mouvement, en ajout seul ;</li>
 *   <li>prévient les gestionnaires du magasin quand l'article atteint son seuil d'alerte (STK-04).</li>
 * </ul>
 * Les appelants (entrées, sorties, inventaires) tracent l'opération au journal d'audit.
 */
@Service
public class MouvementsStock {

    /** Contrôles supplémentaires avant tout mouvement (par exemple : inventaire en cours). */
    public interface Garde {
        void verifier(Magasin magasin, Article article, TypeMouvement type);
    }

    private final StockArticleDepot stocks;
    private final MouvementDepot mouvements;
    private final JdbcClient jdbc;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final Clock horloge;
    private final List<Garde> gardes;

    public MouvementsStock(StockArticleDepot stocks, MouvementDepot mouvements, JdbcClient jdbc, DroitsService droits,
                           NotificationService notifications, Clock horloge, List<Garde> gardes) {
        this.stocks = stocks;
        this.mouvements = mouvements;
        this.jdbc = jdbc;
        this.droits = droits;
        this.notifications = notifications;
        this.horloge = horloge;
        this.gardes = new ArrayList<>(gardes);
    }

    /**
     * Applique une variation de quantité et inscrit le mouvement.
     *
     * @param variation   positive pour une entrée, négative pour une sortie
     * @param complement  renseigne les champs propres à l'opération (entrée, motif, bénéficiaire…)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Mouvement appliquer(Magasin magasin, Article article, TypeMouvement type, int variation,
                               Consumer<Mouvement> complement) {
        if (variation == 0) {
            throw new ErreurMetier("QUANTITE_NULLE", "La quantité doit être différente de zéro.");
        }
        gardes.forEach(g -> g.verifier(magasin, article, type));
        StockArticle stock = verrouiller(magasin, article);
        int avant = stock.getQuantite();
        if (avant + variation < 0) {
            throw new ErreurMetier("STOCK_INSUFFISANT", "Stock insuffisant pour « " + article.getLibelle() + " » : "
                    + avant + " " + article.getUnite() + " disponible(s), " + (-variation) + " demandé(s).");
        }
        stock.appliquer(variation);
        UtilisateurConnecte auteur = CloisonnementService.utilisateurCourant();
        Mouvement m = new Mouvement(magasin, article, type, variation, stock.getQuantite(), horloge.instant(),
                auteur == null ? null : auteur.id());
        if (complement != null) {
            complement.accept(m);
        }
        mouvements.save(m);
        alerterSiSeuilAtteint(magasin, article, avant, stock.getQuantite());
        return m;
    }

    /** Quantité actuelle (0 si l'article n'est jamais entré dans ce magasin). */
    @Transactional(readOnly = true)
    public int quantite(Long magasinId, Long articleId) {
        return stocks.trouver(articleId, magasinId).map(StockArticle::getQuantite).orElse(0);
    }

    /** La ligne de stock de l'article, verrouillée jusqu'à la fin de la transaction et créée si besoin. */
    private StockArticle verrouiller(Magasin magasin, Article article) {
        // Crée la ligne au premier mouvement, sans conflit si deux transactions le font en même temps.
        jdbc.sql("""
                INSERT INTO stock.stock_article (article_id, magasin_id, quantite) VALUES (?, ?, 0)
                ON CONFLICT (article_id, magasin_id) DO NOTHING""")
                .params(article.getId(), magasin.getId()).update();
        return stocks.verrouiller(article.getId(), magasin.getId()).orElseThrow();
    }

    /** STK-04 : alerte au moment où la quantité passe au niveau du seuil ou en dessous, pas à chaque sortie suivante. */
    private void alerterSiSeuilAtteint(Magasin magasin, Article article, int avant, int apres) {
        int seuil = article.getSeuilAlerte();
        if (seuil <= 0 || apres > seuil || avant <= seuil) {
            return;
        }
        List<Long> gestionnaires = droits.titulaires(PermissionsStock.GERER, magasin.getDirectionId());
        notifications.notifierTous(gestionnaires, Module.STOCK, "SEUIL_STOCK",
                "Seuil atteint : " + article.getLibelle(),
                "Il reste " + apres + " " + article.getUnite() + " de « " + article.getLibelle() + " » ("
                        + article.getCode() + ") au magasin « " + magasin.getLibelle() + " » ; seuil d'alerte : "
                        + seuil + ".",
                "/stock/etat?magasin=" + magasin.getId() + "&sousSeuil=true");
    }
}
