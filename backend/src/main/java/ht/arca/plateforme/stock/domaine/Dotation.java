package ht.arca.plateforme.stock.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Dotation régulière d'un service ou d'une direction : une quantité d'un article par période (D-50). */
@Entity
@Table(name = "dotation", schema = "stock")
public class Dotation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @Column(nullable = false)
    private int quantite;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Periodicite periodicite;

    @Column(nullable = false)
    private boolean actif = true;

    protected Dotation() {
    }

    public Dotation(Magasin magasin, Long directionId, Article article, int quantite, Periodicite periodicite) {
        this.magasin = magasin;
        this.directionId = directionId;
        this.article = article;
        this.quantite = quantite;
        this.periodicite = periodicite;
    }

    public Long getId() { return id; }
    public Magasin getMagasin() { return magasin; }
    public Long getDirectionId() { return directionId; }
    public Article getArticle() { return article; }
    public int getQuantite() { return quantite; }
    public void setQuantite(int quantite) { this.quantite = quantite; }
    public Periodicite getPeriodicite() { return periodicite; }
    public void setPeriodicite(Periodicite periodicite) { this.periodicite = periodicite; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
