package ht.arca.plateforme.stock.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Quantité d'un article dans un magasin. Elle ne change que par un {@link Mouvement}, sous
 * verrou de ligne, et ne devient jamais négative (RG-14, contrôlé aussi par la base).
 */
@Entity
@Table(name = "stock_article", schema = "stock")
public class StockArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @Column(nullable = false)
    private int quantite;

    protected StockArticle() {
    }

    public StockArticle(Article article, Magasin magasin) {
        this.article = article;
        this.magasin = magasin;
    }

    public Long getId() { return id; }
    public Article getArticle() { return article; }
    public Magasin getMagasin() { return magasin; }
    public int getQuantite() { return quantite; }

    /** Applique une variation ; à n'appeler qu'en créant le mouvement correspondant. */
    public void appliquer(int variation) {
        if (quantite + variation < 0) {
            throw new IllegalStateException("Stock négatif");
        }
        quantite += variation;
    }
}
