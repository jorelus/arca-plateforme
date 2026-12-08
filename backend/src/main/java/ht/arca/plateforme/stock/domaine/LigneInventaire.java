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

/** Un article inventorié : quantité théorique à l'ouverture, quantité comptée, justification de l'écart. */
@Entity
@Table(name = "ligne_inventaire", schema = "stock")
public class LigneInventaire {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventaire_id")
    private Inventaire inventaire;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @Column(name = "quantite_theorique", nullable = false)
    private int quantiteTheorique;

    @Column(name = "quantite_comptee")
    private Integer quantiteComptee;

    @Column(length = 500)
    private String justification;

    protected LigneInventaire() {
    }

    LigneInventaire(Inventaire inventaire, Article article, int quantiteTheorique) {
        this.inventaire = inventaire;
        this.article = article;
        this.quantiteTheorique = quantiteTheorique;
    }

    /** Écart compté − théorique ; 0 tant que l'article n'est pas compté. */
    public int getEcart() {
        return quantiteComptee == null ? 0 : quantiteComptee - quantiteTheorique;
    }

    public Long getId() { return id; }
    public Article getArticle() { return article; }
    public int getQuantiteTheorique() { return quantiteTheorique; }
    public Integer getQuantiteComptee() { return quantiteComptee; }
    public void setQuantiteComptee(Integer quantiteComptee) { this.quantiteComptee = quantiteComptee; }
    public String getJustification() { return justification; }
    public void setJustification(String justification) { this.justification = justification; }
}
