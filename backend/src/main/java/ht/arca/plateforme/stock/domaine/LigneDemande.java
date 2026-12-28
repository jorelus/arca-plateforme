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

/** Un article demandé, avec la quantité déjà servie. */
@Entity
@Table(name = "ligne_demande", schema = "stock")
public class LigneDemande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demande_id")
    private Demande demande;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @Column(name = "quantite_demandee", nullable = false)
    private int quantiteDemandee;

    @Column(name = "quantite_servie", nullable = false)
    private int quantiteServie;

    protected LigneDemande() {
    }

    LigneDemande(Demande demande, Article article, int quantiteDemandee) {
        this.demande = demande;
        this.article = article;
        this.quantiteDemandee = quantiteDemandee;
    }

    public Long getId() { return id; }
    public Demande getDemande() { return demande; }
    public Article getArticle() { return article; }
    public int getQuantiteDemandee() { return quantiteDemandee; }
    public int getQuantiteServie() { return quantiteServie; }

    public int getReste() {
        return quantiteDemandee - quantiteServie;
    }

    /** Ajoute une quantité servie, sans dépasser ce qui reste à servir. */
    public void servir(int quantite) {
        if (quantite < 0 || quantite > getReste()) {
            throw new IllegalArgumentException("Quantité servie hors limites");
        }
        quantiteServie += quantite;
    }
}
