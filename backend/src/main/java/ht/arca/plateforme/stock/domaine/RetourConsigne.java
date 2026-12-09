package ht.arca.plateforme.stock.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Vides consignés rendus au fournisseur (D-47, RG-28). */
@Entity
@Table(name = "retour_consigne", schema = "stock")
public class RetourConsigne extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @Column(nullable = false)
    private int quantite;

    @Column(nullable = false, length = 200)
    private String fournisseur;

    @Column(length = 50)
    private String reference;

    @Column(name = "date_retour", nullable = false)
    private LocalDate dateRetour;

    @Column(length = 500)
    private String observations;

    protected RetourConsigne() {
    }

    public RetourConsigne(Magasin magasin, Article article, int quantite, String fournisseur, String reference,
                          LocalDate dateRetour, String observations) {
        this.magasin = magasin;
        this.article = article;
        this.quantite = quantite;
        this.fournisseur = fournisseur;
        this.reference = reference;
        this.dateRetour = dateRetour;
        this.observations = observations;
    }

    public Long getId() { return id; }
    public Magasin getMagasin() { return magasin; }
    public Article getArticle() { return article; }
    public int getQuantite() { return quantite; }
    public String getFournisseur() { return fournisseur; }
    public String getReference() { return reference; }
    public LocalDate getDateRetour() { return dateRetour; }
    public String getObservations() { return observations; }
}
