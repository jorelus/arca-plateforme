package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.RetourConsigneDepot;
import ht.arca.plateforme.stock.depot.StockArticleDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.RetourConsigne;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contenants consignés, les gros gallons d'eau (D-47, STK-08, RG-28). Pour chaque article consigné
 * d'un magasin : les pleins reçus (entrées et reprise), les vides déjà rendus, ce que l'ARCA détient
 * encore (reçus − rendus) et, parmi eux, les vides à rendre (détenus − pleins en stock).
 * On ne rend jamais plus de vides qu'il n'y en a : les rendus ne dépassent donc pas les reçus.
 */
@Service
public class ConsigneService {

    private final RetourConsigneDepot retours;
    private final ArticleDepot articles;
    private final StockArticleDepot stocks;
    private final MagasinService magasins;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final JdbcClient jdbc;

    public ConsigneService(RetourConsigneDepot retours, ArticleDepot articles, StockArticleDepot stocks,
                           MagasinService magasins, DroitsService droits, JournalAudit audit, JdbcClient jdbc) {
        this.retours = retours;
        this.articles = articles;
        this.stocks = stocks;
        this.magasins = magasins;
        this.droits = droits;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    public record Etat(Long articleId, String code, String libelle, String unite, BigDecimal montantConsigne,
                       int recus, int rendus, int pleinsEnStock) {
        public int detenus() {
            return recus - rendus;
        }

        public int videsARendre() {
            return Math.max(0, detenus() - pleinsEnStock);
        }

        /** Consigne versée pour les contenants encore détenus, si son montant est connu. */
        public BigDecimal consigneDetenue() {
            return montantConsigne == null ? null : montantConsigne.multiply(BigDecimal.valueOf(detenus()));
        }
    }

    public record SaisieRetour(Long articleId, Integer quantite, String fournisseur, String reference,
                               LocalDate dateRetour, String observations) {
    }

    /** Contenants consignés d'un magasin : pleins, détenus et vides à rendre. */
    @Transactional(readOnly = true)
    public List<Etat> etat(Long magasinId) {
        magasins.consulte(magasinId);
        // Les articles consignés actifs, et les anciens tant que le magasin en a eu.
        return jdbc.sql(REQUETE_ETAT_BASE + """
                         AND (a.actif OR a.id IN (SELECT article_id FROM stock.stock_article WHERE magasin_id = :m))
                        ORDER BY a.libelle""")
                .param("m", magasinId).query(Etat.class).list();
    }

    /** Enregistre le retour de contenants vides au fournisseur. */
    @Transactional
    public RetourConsigne rendre(Long magasinId, SaisieRetour s) {
        Magasin magasin = magasins.gere(magasinId);
        Article a = articles.findById(s.articleId() == null ? -1L : s.articleId())
                .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Article inconnu."));
        if (!a.isConsigne()) {
            throw new ErreurMetier("NON_CONSIGNE", "« " + a.getLibelle() + " » n'est pas un contenant consigné.");
        }
        if (s.quantite() == null || s.quantite() <= 0) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Le nombre de vides rendus doit être supérieur à zéro.");
        }
        if (s.fournisseur() == null || s.fournisseur().isBlank()) {
            throw new ErreurMetier("FOURNISSEUR_VIDE", "Le fournisseur est obligatoire.");
        }
        if (s.dateRetour() == null || s.dateRetour().isAfter(droits.aujourdhui())) {
            throw new ErreurMetier("DATE_INVALIDE", "La date du retour est obligatoire et ne peut pas être future.");
        }
        // Verrou sur la ligne de stock : deux retours simultanés ne rendent pas deux fois les mêmes vides.
        stocks.verrouiller(a.getId(), magasinId);
        Etat e = etatArticle(magasinId, a.getId());
        if (s.quantite() > e.videsARendre()) {
            throw new ErreurMetier("TROP_DE_VIDES", "Il y a " + e.videsARendre() + " vide(s) de « " + a.getLibelle()
                    + " » à rendre : vous ne pouvez pas en rendre " + s.quantite() + ".");
        }
        RetourConsigne r = retours.save(new RetourConsigne(magasin, a, s.quantite(), s.fournisseur().trim(),
                Versions.nettoyer(s.reference()), s.dateRetour(), Versions.nettoyer(s.observations())));
        Map<String, Object> apres = new LinkedHashMap<>();
        apres.put("magasin", magasin.getCode());
        apres.put("article", a.getCode());
        apres.put("quantite", r.getQuantite());
        apres.put("fournisseur", r.getFournisseur());
        apres.put("reference", r.getReference());
        apres.put("date_retour", r.getDateRetour().toString());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION, "Retour de " + r.getQuantite()
                        + " vide(s) consigné(s) « " + a.getLibelle() + " » à " + r.getFournisseur())
                .entite("retour_consigne", r.getId()).apres(apres).construire());
        return r;
    }

    @Transactional(readOnly = true)
    public Page<RetourConsigne> retours(Long magasinId, Pageable page) {
        magasins.consulte(magasinId);
        return retours.duMagasin(magasinId, page);
    }

    private Etat etatArticle(Long magasinId, Long articleId) {
        return jdbc.sql(REQUETE_ETAT_BASE + " AND a.id = :a").param("m", magasinId).param("a", articleId)
                .query(Etat.class).single();
    }

    private static final String REQUETE_ETAT_BASE = """
            SELECT a.id AS article_id, a.code, a.libelle, a.unite, a.montant_consigne,
                   coalesce((SELECT sum(m.quantite) FROM stock.mouvement m WHERE m.magasin_id = :m
                             AND m.article_id = a.id AND m.type IN ('ENTREE', 'REPRISE')), 0)::int AS recus,
                   coalesce((SELECT sum(r.quantite) FROM stock.retour_consigne r WHERE r.magasin_id = :m
                             AND r.article_id = a.id), 0)::int AS rendus,
                   coalesce((SELECT s.quantite FROM stock.stock_article s WHERE s.magasin_id = :m
                             AND s.article_id = a.id), 0) AS pleins_en_stock
            FROM stock.article a
            WHERE a.consigne""";
}
